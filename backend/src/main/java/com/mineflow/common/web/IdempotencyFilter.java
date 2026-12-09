package com.mineflow.common.web;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Optional;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mineflow.common.security.CurrentUser;
import com.mineflow.common.security.SecurityUtils;
import com.mineflow.common.util.Hashing;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.ContentCachingResponseWrapper;

/**
 * Implements the Idempotency-Key header for authenticated POST requests. A retried request with the
 * same key and identical payload receives the original response; a different payload under the same
 * key is rejected with 422; a concurrent duplicate receives 409.
 * Multipart uploads are excluded because their bodies are consumed by the container.
 */
@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class IdempotencyFilter extends OncePerRequestFilter {

    public static final String HEADER = "Idempotency-Key";
    private static final int MAX_KEY_LENGTH = 255;

    private final IdempotencyStore store;
    private final ObjectMapper objectMapper;

    public IdempotencyFilter(IdempotencyStore store, ObjectMapper objectMapper) {
        this.store = store;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String contentType = request.getContentType();
        return !"POST".equalsIgnoreCase(request.getMethod())
                || request.getHeader(HEADER) == null
                || !request.getRequestURI().startsWith("/api/")
                || (contentType != null && contentType.toLowerCase().startsWith("multipart/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Optional<CurrentUser> user = SecurityUtils.findCurrentUser();
        if (user.isEmpty()) {
            chain.doFilter(request, response);
            return;
        }
        String key = request.getHeader(HEADER).trim();
        if (key.isEmpty() || key.length() > MAX_KEY_LENGTH) {
            FilterResponses.writeProblem(objectMapper, request, response, 400, "invalid-idempotency-key",
                    "Invalid idempotency key", "Idempotency-Key must be between 1 and 255 characters.");
            return;
        }

        CachedBodyHttpServletRequest cachedRequest = new CachedBodyHttpServletRequest(request);
        String fingerprint = request.getMethod() + " " + request.getRequestURI() + "\n"
                + user.get().userId() + "\n" + new String(cachedRequest.getBody(), StandardCharsets.UTF_8);
        String requestHash = Hashing.sha256Hex(fingerprint);

        IdempotencyStore.Outcome outcome = store.claim(user.get().tenantId(), key, requestHash);
        switch (outcome) {
            case IdempotencyStore.Replay replay -> {
                response.setStatus(replay.status());
                response.setHeader("Idempotent-Replayed", "true");
                if (replay.contentType() != null) {
                    response.setContentType(replay.contentType());
                }
                if (replay.body() != null) {
                    response.getOutputStream().write(replay.body().getBytes(StandardCharsets.UTF_8));
                }
            }
            case IdempotencyStore.InProgress ignored -> FilterResponses.writeProblem(objectMapper, request, response,
                    409, "idempotency-in-progress", "Request in progress",
                    "A request with this Idempotency-Key is still being processed.");
            case IdempotencyStore.Mismatch ignored -> FilterResponses.writeProblem(objectMapper, request, response,
                    422, "idempotency-key-reused", "Idempotency key reused",
                    "This Idempotency-Key was already used with a different request payload.");
            case IdempotencyStore.Claimed ignored -> {
                ContentCachingResponseWrapper wrapped = new ContentCachingResponseWrapper(response);
                boolean stored = false;
                try {
                    chain.doFilter(cachedRequest, wrapped);
                    int status = wrapped.getStatus();
                    if (status < 500) {
                        String body = new String(wrapped.getContentAsByteArray(), StandardCharsets.UTF_8);
                        store.complete(user.get().tenantId(), key, status, body, wrapped.getContentType());
                        stored = true;
                    }
                } finally {
                    if (!stored) {
                        store.release(user.get().tenantId(), key);
                    }
                    wrapped.copyBodyToResponse();
                }
            }
        }
    }
}
