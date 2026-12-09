package com.mineflow.reconciliation.infrastructure;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.mineflow.reconciliation.domain.Reconciliation;
import com.mineflow.reconciliation.domain.ReconciliationStatus;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ReconciliationRepository extends JpaRepository<Reconciliation, UUID> {

    List<Reconciliation> findByInvoiceIdAndStatusIn(UUID invoiceId, Collection<ReconciliationStatus> statuses);

    Optional<Reconciliation> findFirstByInvoiceIdOrderByPerformedAtDesc(UUID invoiceId);
}
