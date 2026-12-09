package com.mineflow.integration.infrastructure.connector.rest;

import java.net.URI;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

import com.mineflow.common.config.MineflowProperties;
import com.mineflow.integration.application.connector.CanonicalPurchaseOrder;
import com.mineflow.integration.application.connector.ConnectionTestResult;
import com.mineflow.integration.application.connector.ConnectorContext;
import com.mineflow.integration.application.connector.PurchaseOrderBatch;
import com.mineflow.integration.application.connector.PurchaseOrderSource;
import com.mineflow.integration.domain.IntegrationEnums.Capability;
import com.mineflow.integration.domain.IntegrationEnums.SystemType;

import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Pulls purchase orders that are already in MineFlow's canonical JSON format from any REST endpoint
 * (for example a customer-built middleware or an iPaaS flow). Vendor-specific connectors (SAP, Sage)
 * follow the same contract but map from the vendor's own API.
 *
 * Configuration: baseUrl (required), purchaseOrdersPath (default /purchase-orders),
 * healthPath (default /health), apiKeyHeader (default X-API-Key). Credentials: apiKey (optional).
 */
@Component
public class GenericRestConnector implements PurchaseOrderSource {

    private final RestClient.Builder restClientBuilder;
    private final MineflowProperties properties;

    public GenericRestConnector(RestClient.Builder restClientBuilder, MineflowProperties properties) {
        this.restClientBuilder = restClientBuilder;
        this.properties = properties;
    }

    @Override
    public SystemType systemType() {
        return SystemType.GENERIC_REST;
    }

    @Override
    public Set<Capability> capabilities() {
        return EnumSet.of(Capability.TEST_CONNECTION, Capability.IMPORT_PURCHASE_ORDERS);
    }

    @Override
    public List<String> validateConfiguration(ConnectorContext context) {
        List<String> errors = new ArrayList<>();
        String baseUrl = context.config("baseUrl", null);
        if (baseUrl == null) {
            errors.add("baseUrl is required");
            return errors;
        }
        try {
            URI uri = URI.create(baseUrl);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase();
            boolean allowed = scheme.equals("https")
                    || (scheme.equals("http") && properties.integrations().allowInsecureHttp());
            if (!allowed) {
                errors.add("baseUrl must use https");
            }
            if (uri.getHost() == null) {
                errors.add("baseUrl must include a host");
            }
        } catch (IllegalArgumentException e) {
            errors.add("baseUrl is not a valid URL");
        }
        return errors;
    }

    @Override
    public ConnectionTestResult testConnection(ConnectorContext context) {
        try {
            client(context).get().uri(context.config("healthPath", "/health")).retrieve().toBodilessEntity();
            return ConnectionTestResult.ok("Connected to " + context.config("baseUrl", ""));
        } catch (RestClientResponseException e) {
            return ConnectionTestResult.failed("Remote system responded with HTTP " + e.getStatusCode().value());
        } catch (RestClientException e) {
            return ConnectionTestResult.failed("Could not reach the remote system: " + e.getClass().getSimpleName());
        }
    }

    @Override
    public PurchaseOrderBatch fetchPurchaseOrders(ConnectorContext context) {
        UriComponentsBuilder path = UriComponentsBuilder.fromPath(context.config("purchaseOrdersPath", "/purchase-orders"));
        if (context.lastSuccessAt() != null) {
            path.queryParam("since", context.lastSuccessAt().toString());
        }
        try {
            List<CanonicalPurchaseOrder> orders = client(context).get().uri(path.build().toUriString())
                    .retrieve()
                    .body(new ParameterizedTypeReference<List<CanonicalPurchaseOrder>>() {
                    });
            return new PurchaseOrderBatch(orders == null ? List.of() : orders, List.of());
        } catch (RestClientResponseException e) {
            throw new IllegalStateException("Remote system responded with HTTP " + e.getStatusCode().value());
        } catch (RestClientException e) {
            throw new IllegalStateException("Could not read purchase orders: " + e.getClass().getSimpleName());
        }
    }

    private RestClient client(ConnectorContext context) {
        List<String> errors = validateConfiguration(context);
        if (!errors.isEmpty()) {
            throw new IllegalStateException("Invalid configuration: " + String.join("; ", errors));
        }
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.integrations().httpTimeout());
        requestFactory.setReadTimeout(properties.integrations().httpTimeout());
        RestClient.Builder builder = restClientBuilder.clone()
                .requestFactory(requestFactory)
                .baseUrl(context.config("baseUrl", ""));
        String apiKey = context.credentials().get("apiKey");
        if (apiKey != null && !apiKey.isBlank()) {
            builder.defaultHeader(context.config("apiKeyHeader", "X-API-Key"), apiKey);
        }
        return builder.build();
    }
}
