// Types mirror the backend's REST contracts (see /v3/api-docs).

export type UUID = string;

export type OrganisationType = 'MINING_OPERATOR' | 'SUPPLIER' | 'LOGISTICS_PROVIDER' | 'MINING_CONTRACTOR' | 'PLATFORM';
export type TenantStatus = 'PENDING' | 'ACTIVE' | 'SUSPENDED' | 'TERMINATED';
export type Role =
  | 'PLATFORM_ADMIN' | 'ORG_ADMIN' | 'PROCUREMENT_MANAGER' | 'PROCUREMENT_OFFICER' | 'SUPPLIER_ADMIN'
  | 'SUPPLIER_OPERATOR' | 'WAREHOUSE_MANAGER' | 'FINANCE_MANAGER' | 'FINANCE_OFFICER' | 'AUDITOR';

export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface AuthTokens {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  tenantId: UUID;
  roles: Role[];
}

export interface TenantSummary {
  id: UUID;
  name: string;
  organisationType: OrganisationType;
  status: TenantStatus;
}

export interface Me {
  userId: UUID;
  email: string;
  firstName: string;
  lastName: string;
  organisation: TenantSummary;
  roles: Role[];
}

export interface Tenant {
  id: UUID;
  name: string;
  organisationType: OrganisationType;
  registrationNumber?: string;
  status: TenantStatus;
  createdAt: string;
  updatedAt: string;
}

export interface Supplier {
  id: UUID;
  name: string;
  organisationType: OrganisationType;
  registrationNumber?: string;
}

export type RelationshipStatus = 'PENDING' | 'ACTIVE' | 'SUSPENDED' | 'TERMINATED';

export interface Relationship {
  id: UUID;
  customerTenantId: UUID;
  customerName?: string;
  supplierTenantId: UUID;
  supplierName?: string;
  supplierCode?: string;
  status: RelationshipStatus;
  createdAt: string;
}

export interface TenantUser {
  userId: UUID;
  email: string;
  firstName: string;
  lastName: string;
  accountStatus: 'ACTIVE' | 'SUSPENDED';
  roles: Role[];
  suspendedRoles: Role[];
}

export type PurchaseOrderStatus =
  | 'DRAFT' | 'SUBMITTED' | 'ACKNOWLEDGED' | 'PARTIALLY_CONFIRMED' | 'REJECTED'
  | 'PARTIALLY_RECEIVED' | 'FULLY_RECEIVED' | 'CLOSED' | 'CANCELLED';

export interface PurchaseOrderLine {
  id: UUID;
  lineNumber: number;
  itemCode: string;
  description: string;
  quantity: number;
  unitOfMeasure: string;
  unitPrice: number;
  taxRate: number;
  lineTotal: number;
  taxAmount: number;
  quantityReceived: number;
  quantityRejected: number;
  quantityOutstanding: number;
}

export interface PurchaseOrder {
  id: UUID;
  tenantId: UUID;
  supplierTenantId: UUID;
  sourceSystem: string;
  externalReference?: string;
  orderNumber: string;
  orderDate: string;
  currencyCode: string;
  subtotal: number;
  taxAmount: number;
  totalAmount: number;
  status: PurchaseOrderStatus;
  supplierReference?: string;
  estimatedDeliveryDate?: string;
  supplierComments?: string;
  statusReason?: string;
  createdAt: string;
  updatedAt: string;
  items: PurchaseOrderLine[];
}

export interface PurchaseOrderSummary {
  id: UUID;
  tenantId: UUID;
  supplierTenantId: UUID;
  orderNumber: string;
  externalReference?: string;
  orderDate: string;
  currencyCode: string;
  totalAmount: number;
  status: PurchaseOrderStatus;
  createdAt: string;
}

export type DeliveryStatus = 'PLANNED' | 'DISPATCHED' | 'IN_TRANSIT' | 'DELIVERED' | 'PARTIALLY_DELIVERED' | 'FAILED' | 'CANCELLED';

export interface Delivery {
  id: UUID;
  tenantId: UUID;
  purchaseOrderId: UUID;
  supplierTenantId: UUID;
  deliveryReference: string;
  expectedDate?: string;
  dispatchedAt?: string;
  actualDeliveryDate?: string;
  status: DeliveryStatus;
  carrier?: string;
  notes?: string;
  createdAt: string;
  items: { id: UUID; purchaseOrderItemId: UUID; quantity: number }[];
}

export interface DocumentInfo {
  id: UUID;
  documentType: 'PROOF_OF_DELIVERY' | 'DELIVERY_NOTE' | 'INVOICE' | 'OTHER';
  fileName: string;
  contentType: string;
  sizeBytes: number;
  createdAt: string;
}

export interface GoodsReceived {
  id: UUID;
  tenantId: UUID;
  purchaseOrderId: UUID;
  deliveryId?: UUID;
  supplierTenantId: UUID;
  receiptReference: string;
  receivedAt: string;
  status: string;
  notes?: string;
  items: {
    id: UUID;
    purchaseOrderItemId: UUID;
    quantityExpected: number;
    quantityReceived: number;
    quantityRejected: number;
    rejectionReason?: string;
  }[];
}

export type InvoiceStatus = 'RECEIVED' | 'VALIDATING' | 'MATCHED' | 'DISCREPANCY' | 'APPROVED' | 'REJECTED' | 'EXPORTED';

export interface Invoice {
  id: UUID;
  tenantId: UUID;
  supplierTenantId: UUID;
  purchaseOrderId: UUID;
  invoiceNumber: string;
  invoiceDate: string;
  currencyCode: string;
  subtotal: number;
  taxAmount: number;
  totalAmount: number;
  status: InvoiceStatus;
  exportedAt?: string;
  createdAt: string;
  items: {
    id: UUID;
    lineNumber: number;
    purchaseOrderItemId?: UUID;
    itemCode: string;
    description?: string;
    quantity: number;
    unitPrice: number;
    taxRate: number;
    lineTotal: number;
    taxAmount: number;
  }[];
}

export type DiscrepancyType =
  | 'QUANTITY_MISMATCH' | 'PRICE_MISMATCH' | 'SUPPLIER_MISMATCH' | 'DUPLICATE_INVOICE' | 'MISSING_PURCHASE_ORDER'
  | 'MISSING_GOODS_RECEIVED' | 'CURRENCY_MISMATCH' | 'TAX_MISMATCH' | 'TOTAL_MISMATCH' | 'ITEM_MISMATCH';

export interface Discrepancy {
  id: UUID;
  reconciliationId: UUID;
  type: DiscrepancyType;
  lineReference?: string;
  expectedValue?: string;
  actualValue?: string;
  message: string;
  status: 'OPEN' | 'ACCEPTED' | 'REJECTED' | 'SUPERSEDED';
  createdAt: string;
}

export interface Reconciliation {
  id: UUID;
  tenantId: UUID;
  invoiceId: UUID;
  purchaseOrderId: UUID;
  supplierTenantId: UUID;
  status: 'MATCHED' | 'EXCEPTIONS' | 'RESOLVED_APPROVED' | 'RESOLVED_REJECTED' | 'SUPERSEDED';
  performedBy?: UUID;
  performedAt: string;
  resolvedAt?: string;
  resolutionComment?: string;
  discrepancies: Discrepancy[];
}

export interface ToleranceSettings {
  priceTolerancePercent: number;
  quantityTolerancePercent: number;
  amountTolerance: number;
  autoApproveMatched: boolean;
}

export type SystemType = 'CSV_FILE' | 'GENERIC_REST' | 'SAGE' | 'SAP';

export interface Integration {
  id: UUID;
  systemType: SystemType;
  integrationName: string;
  environment: 'PRODUCTION' | 'SANDBOX' | 'TEST';
  configuration: Record<string, string>;
  hasCredentials: boolean;
  capabilities: ('TEST_CONNECTION' | 'IMPORT_PURCHASE_ORDERS' | 'EXPORT_INVOICES')[];
  syncFrequencyMinutes?: number;
  status: 'ACTIVE' | 'DISABLED' | 'ERROR';
  lastRunAt?: string;
  lastRunStatus?: string;
  lastSuccessAt?: string;
  createdAt: string;
}

export interface IntegrationRun {
  id: UUID;
  operation: string;
  trigger: string;
  status: 'RUNNING' | 'SUCCEEDED' | 'PARTIAL' | 'FAILED';
  recordsProcessed: number;
  recordsSucceeded: number;
  recordsSkipped: number;
  recordsFailed: number;
  message?: string;
  startedAt: string;
  finishedAt?: string;
}

export interface Notification {
  id: UUID;
  eventType: string;
  title: string;
  message: string;
  entityType?: string;
  entityId?: UUID;
  readAt?: string;
  createdAt: string;
}

export interface AuditEvent {
  id: UUID;
  tenantId?: UUID;
  actorTenantId?: UUID;
  actorUserId?: UUID;
  entityType: string;
  entityId?: UUID;
  action: string;
  oldValues?: Record<string, unknown>;
  newValues?: Record<string, unknown>;
  correlationId?: string;
  createdAt: string;
}

export type Dashboard = {
  organisationType: OrganisationType;
  platform?: {
    organisationsByStatus: Record<string, number>;
    outboxByStatus: Record<string, number>;
    integrationsByStatus: Record<string, number>;
    failedIntegrationRunsLast24h: number;
  };
  buyer?: {
    purchaseOrdersByStatus: Record<string, number>;
    awaitingSupplierConfirmation: number;
    deliveriesInTransit: number;
    delayedDeliveries: number;
    supplierPerformance: {
      supplierTenantId: UUID;
      supplierName: string;
      deliveries: number;
      lateDeliveries: number;
      failedDeliveries: number;
    }[];
  };
  warehouse?: {
    expectedDeliveries: number;
    outstandingGoodsReceipts: number;
    partialDeliveries: number;
    rejectedOrDamagedUnits: number;
    receiptsLast30Days: number;
  };
  finance?: {
    invoicesByStatus: Record<string, number>;
    openDiscrepanciesByType: Record<string, number>;
    awaitingApproval: number;
  };
  supplier?: {
    newPurchaseOrders: number;
    confirmedOrders: number;
    expectedDeliveries: number;
    completedDeliveries: number;
    invoicesByStatus: Record<string, number>;
  };
  integrationHealth: Record<string, number>;
};
