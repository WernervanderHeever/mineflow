package com.mineflow.common.config;

import java.time.Duration;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * All MineFlow-specific configuration, bound from the {@code mineflow.*} namespace.
 */
@ConfigurationProperties(prefix = "mineflow")
public record MineflowProperties(
        @DefaultValue Security security,
        @DefaultValue Outbox outbox,
        @DefaultValue RateLimit rateLimit,
        @DefaultValue Idempotency idempotency,
        @DefaultValue Documents documents,
        @DefaultValue Bootstrap bootstrap,
        @DefaultValue Integrations integrations,
        @DefaultValue Notifications notifications) {

    public record Security(
            String jwtSecret,
            @DefaultValue("mineflow") String jwtIssuer,
            @DefaultValue("PT15M") Duration accessTokenTtl,
            @DefaultValue("P7D") Duration refreshTokenTtl,
            String credentialKey,
            @DefaultValue("http://localhost:5173") List<String> corsAllowedOrigins) {
    }

    public record Outbox(
            @DefaultValue("true") boolean relayEnabled,
            @DefaultValue("100") int batchSize,
            @DefaultValue("10") int maxAttempts,
            @DefaultValue("mineflow.events") String exchange) {
    }

    public record RateLimit(
            @DefaultValue("true") boolean enabled,
            @DefaultValue("600") int requestsPerMinute) {
    }

    public record Idempotency(@DefaultValue("PT24H") Duration ttl) {
    }

    public record Documents(
            @DefaultValue("./data/documents") String storagePath,
            @DefaultValue({"application/pdf", "image/png", "image/jpeg"}) List<String> allowedContentTypes) {
    }

    public record Bootstrap(String adminEmail, String adminPassword) {
    }

    public record Integrations(
            @DefaultValue("false") boolean allowInsecureHttp,
            @DefaultValue("true") boolean schedulerEnabled,
            @DefaultValue("PT30S") Duration httpTimeout) {
    }

    public record Notifications(
            @DefaultValue("log") String emailMode,
            @DefaultValue("noreply@mineflow.local") String fromAddress) {
    }
}
