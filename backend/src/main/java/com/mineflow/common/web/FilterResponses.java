package com.mineflow.common.web;

import java.io.IOException;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mineflow.common.exception.Problems;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Writes problem+json responses from servlet filters, which run outside Spring MVC's exception handling.
 */
final class FilterResponses {

    private FilterResponses() {
    }

    static void writeProblem(ObjectMapper objectMapper, HttpServletRequest request, HttpServletResponse response,
                             int status, String type, String title, String detail) throws IOException {
        response.setStatus(status);
        response.setContentType("application/problem+json");
        objectMapper.writeValue(response.getOutputStream(),
                Problems.asMap(status, type, title, detail, request.getRequestURI()));
    }
}
