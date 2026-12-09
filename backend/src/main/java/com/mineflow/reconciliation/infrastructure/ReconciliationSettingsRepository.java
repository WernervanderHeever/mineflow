package com.mineflow.reconciliation.infrastructure;

import java.util.UUID;

import com.mineflow.reconciliation.domain.ReconciliationSettings;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReconciliationSettingsRepository extends JpaRepository<ReconciliationSettings, UUID> {
}
