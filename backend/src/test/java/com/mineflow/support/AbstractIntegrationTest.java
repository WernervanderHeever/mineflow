package com.mineflow.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.containers.RabbitMQContainer;

/**
 * Boots the full application against real PostgreSQL and RabbitMQ (Testcontainers). Containers are
 * singletons shared by all integration test classes so the Spring context can be cached.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
public abstract class AbstractIntegrationTest {

    protected static final String PLATFORM_ADMIN_EMAIL = "platform-admin@mineflow.test";
    protected static final String PLATFORM_ADMIN_PASSWORD = "Platform-Admin-Test-2026!";
    protected static final String PASSWORD = "Correct-Horse-Battery-9";

    @ServiceConnection
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine");

    @ServiceConnection
    static final RabbitMQContainer RABBIT = new RabbitMQContainer("rabbitmq:3.13-management-alpine");

    static {
        POSTGRES.start();
        RABBIT.start();
    }

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    /** An activated organisation with its first administrator logged in. */
    protected record Org(UUID tenantId, String adminEmail, String token) {
    }

    protected String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@example.test";
    }

    protected String login(String email, String password) throws Exception {
        JsonNode body = json(mockMvc.perform(post("/api/v1/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("email", email, "password", password)))).andReturn(), 200);
        return body.get("accessToken").asText();
    }

    protected Org registerActiveOrganisation(String name, String organisationType) throws Exception {
        String email = uniqueEmail(organisationType.toLowerCase());
        JsonNode registered = json(mockMvc.perform(post("/api/v1/tenants")
                .contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of(
                        "name", name,
                        "organisationType", organisationType,
                        "registrationNumber", "2026/" + UUID.randomUUID().toString().substring(0, 6),
                        "admin", Map.of("email", email, "password", PASSWORD, "firstName", "Test",
                                "lastName", "Admin"))))).andReturn(), 201);
        UUID tenantId = UUID.fromString(registered.get("tenantId").asText());

        String platformToken = login(PLATFORM_ADMIN_EMAIL, PLATFORM_ADMIN_PASSWORD);
        json(mockMvc.perform(auth(post("/api/v1/platform/tenants/" + tenantId + "/activate"), platformToken))
                .andReturn(), 200);
        return new Org(tenantId, email, login(email, PASSWORD));
    }

    protected String addUser(Org org, String role) throws Exception {
        String email = uniqueEmail(role.toLowerCase());
        json(mockMvc.perform(auth(post("/api/v1/tenants/" + org.tenantId() + "/users"), org.token())
                .contentType(MediaType.APPLICATION_JSON)
                .content(write(Map.of("email", email, "password", PASSWORD, "firstName", "Test",
                        "lastName", role, "roles", List.of(role))))).andReturn(), 201);
        return login(email, PASSWORD);
    }

    protected MockHttpServletRequestBuilder auth(MockHttpServletRequestBuilder request, String token) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
    }

    protected JsonNode postJson(String url, String token, Object body, int expectedStatus) throws Exception {
        return json(mockMvc.perform(auth(post(url), token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(write(body))).andReturn(), expectedStatus);
    }

    protected JsonNode postEmpty(String url, String token, int expectedStatus) throws Exception {
        return json(mockMvc.perform(auth(post(url), token)).andReturn(), expectedStatus);
    }

    protected JsonNode getJson(String url, String token, int expectedStatus) throws Exception {
        return json(mockMvc.perform(auth(get(url), token)).andReturn(), expectedStatus);
    }

    protected JsonNode json(MvcResult result, int expectedStatus) throws Exception {
        String content = result.getResponse().getContentAsString();
        if (result.getResponse().getStatus() != expectedStatus) {
            throw new AssertionError("Expected HTTP " + expectedStatus + " but got " + result.getResponse().getStatus()
                    + " for " + result.getRequest().getMethod() + " " + result.getRequest().getRequestURI()
                    + ": " + content);
        }
        return content.isEmpty() ? objectMapper.createObjectNode() : objectMapper.readTree(content);
    }

    protected String write(Object value) throws Exception {
        return objectMapper.writeValueAsString(value);
    }
}
