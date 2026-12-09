package com.mineflow.invoicing.application;

import java.util.UUID;

/**
 * In-process application event published when a supplier submits an invoice. The reconciliation
 * module reacts after commit to run three-way matching automatically.
 */
public record InvoiceSubmittedEvent(UUID invoiceId) {
}
