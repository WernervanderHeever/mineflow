package com.mineflow.integration.application;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Runs scheduled pull synchronisation for integrations that have a sync frequency configured and
 * whose connector supports pulling (systems without APIs use controlled file exchange instead).
 * With several instances, introduce a distributed lock (e.g. ShedLock/Redis) before enabling this
 * on more than one node (see ADR-0013).
 */
@Component
@ConditionalOnProperty(prefix = "mineflow.integrations", name = "scheduler-enabled", havingValue = "true",
        matchIfMissing = true)
public class IntegrationScheduler {

    private static final Logger log = LoggerFactory.getLogger(IntegrationScheduler.class);

    private final IntegrationService integrationService;

    public IntegrationScheduler(IntegrationService integrationService) {
        this.integrationService = integrationService;
    }

    @Scheduled(fixedDelayString = "PT1M", initialDelayString = "PT1M")
    public void runDueIntegrations() {
        for (UUID integrationId : integrationService.findDueForScheduledSync(Instant.now())) {
            try {
                integrationService.syncScheduled(integrationId);
            } catch (RuntimeException e) {
                log.warn("Scheduled sync of integration {} failed: {}", integrationId, e.getMessage());
            }
        }
    }
}
