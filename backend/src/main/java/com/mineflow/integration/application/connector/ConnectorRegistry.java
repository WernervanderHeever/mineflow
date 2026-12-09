package com.mineflow.integration.application.connector;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mineflow.integration.domain.IntegrationEnums.SystemType;

import org.springframework.stereotype.Component;

/**
 * Discovers connector beans. Adding a vendor means adding a connector bean; the procurement domain
 * is untouched. SAP and Sage connectors are deliberately absent until they can be built against real
 * vendor documentation and API permissions.
 */
@Component
public class ConnectorRegistry {

    private final Map<SystemType, ExternalSystemConnector> connectors = new EnumMap<>(SystemType.class);

    public ConnectorRegistry(List<ExternalSystemConnector> available) {
        for (ExternalSystemConnector connector : available) {
            if (connectors.put(connector.systemType(), connector) != null) {
                throw new IllegalStateException("Duplicate connector for " + connector.systemType());
            }
        }
    }

    public Optional<ExternalSystemConnector> find(SystemType type) {
        return Optional.ofNullable(connectors.get(type));
    }

    public <T extends ExternalSystemConnector> Optional<T> find(SystemType type, Class<T> capability) {
        return find(type).filter(capability::isInstance).map(capability::cast);
    }
}
