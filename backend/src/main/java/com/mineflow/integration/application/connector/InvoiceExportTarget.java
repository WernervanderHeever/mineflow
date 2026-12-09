package com.mineflow.integration.application.connector;

import java.util.List;

import com.mineflow.invoicing.application.InvoiceFacade.InvoiceView;

/**
 * A connector that delivers approved invoices to the customer's financial system.
 */
public interface InvoiceExportTarget extends ExternalSystemConnector {

    ExportFile exportInvoices(ConnectorContext context, List<InvoiceView> invoices);

    record ExportFile(String fileName, String contentType, byte[] content) {
    }
}
