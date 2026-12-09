package com.mineflow.integration.application.connector;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * Everything a connector needs for one execution. Credentials are decrypted only for the duration of
 * the call and must never be logged.
 */
public record ConnectorContext(UUID integrationId, UUID tenantId, Map<String, String> configuration,
                               Map<String, String> credentials, Instant lastSuccessAt) {

    public String config(String key, String defaultValue) {
        String value = configuration.get(key);
        return value == null || value.isBlank() ? defaultValue : value.trim();
    }

    public boolean flag(String key) {
        return Boolean.parseBoolean(configuration.getOrDefault(key, "false"));
    }

    @Override
    public String toString() {
        return "ConnectorContext[integrationId=" + integrationId + ", tenantId=" + tenantId + "]";
    }
}
