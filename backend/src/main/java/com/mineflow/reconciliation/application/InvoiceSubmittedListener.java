package com.mineflow.reconciliation.application;

import com.mineflow.invoicing.application.InvoiceSubmittedEvent;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

/**
 * Runs three-way matching automatically once a submitted invoice has been committed. Runs
 * asynchronously as the system (not as the submitting supplier user). If it fails, the invoice stays
 * RECEIVED and finance can trigger validation manually.
 */
@Component
public class InvoiceSubmittedListener {

    private static final Logger log = LoggerFactory.getLogger(InvoiceSubmittedListener.class);

    private final ReconciliationService reconciliationService;

    public InvoiceSubmittedListener(ReconciliationService reconciliationService) {
        this.reconciliationService = reconciliationService;
    }

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onInvoiceSubmitted(InvoiceSubmittedEvent event) {
        try {
            reconciliationService.reconcileAutomatically(event.invoiceId());
        } catch (RuntimeException ex) {
            log.warn("Automatic reconciliation failed for invoice {}; it can be validated manually",
                    event.invoiceId(), ex);
        }
    }
}
