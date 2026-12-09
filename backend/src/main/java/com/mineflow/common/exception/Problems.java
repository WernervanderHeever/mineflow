package com.mineflow.common.exception;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

import com.mineflow.common.web.CorrelationIdFilter;

import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;

/**
 * Builds RFC 9457 problem details with MineFlow's conventions (type URI, correlation id).
 */
public final class Problems {

    public static final String TYPE_BASE = "https://api.mineflow.example/problems/";

    private Problems() {
    }

    public static ProblemDetail of(HttpStatusCode status, String type, String title, String detail, String instance) {
        ProblemDetail problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setType(URI.create(TYPE_BASE + type));
        problem.setTitle(title);
        if (instance != null) {
            problem.setInstance(URI.create(instance));
        }
        problem.setProperty("correlationId", CorrelationIdFilter.current());
        return problem;
    }

    /** Plain map form for writing problems from servlet filters (outside Spring MVC). */
    public static Map<String, Object> asMap(int status, String type, String title, String detail, String instance) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("type", TYPE_BASE + type);
        body.put("title", title);
        body.put("status", status);
        body.put("detail", detail);
        body.put("instance", instance);
        body.put("correlationId", CorrelationIdFilter.current());
        return body;
    }
}
