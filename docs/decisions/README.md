# Architecture Decision Records

Decisions required by section 21 of the engineering specification. Each record states the decision,
why it was taken, and what would make us revisit it. Status values: **Accepted** (implemented),
**Proposed** (direction agreed, not yet implemented), **Open** (needs a decision before production).

| ADR | Topic | Status |
|---|---|---|
| [0001](0001-authentication.md) | Authentication provider and identity lifecycle | Accepted |
| [0002](0002-multi-tenancy.md) | Multi-tenant enforcement strategy | Accepted |
| [0003](0003-database-indexing-and-transactions.md) | Database indexing and transaction strategy | Accepted |
| [0004](0004-supplier-relationship-model.md) | Supplier organisation relationship model | Accepted |
| [0005](0005-external-identifiers-and-idempotency.md) | External identifier and idempotency design | Accepted |
| [0006](0006-outbox-and-consumers.md) | Outbox and message-consumer implementation | Accepted |
| [0007](0007-document-storage.md) | Document storage and access controls | Accepted (local), Proposed (S3) |
| [0008](0008-integration-credentials.md) | Integration credential management | Accepted |
| [0009](0009-financial-precision-and-tax.md) | Financial precision and tax handling | Accepted |
| [0010](0010-data-retention-popia.md) | Data retention and POPIA | Open |
| [0011](0011-backup-and-recovery.md) | Backup and disaster recovery | Open |
| [0012](0012-deployment-provider.md) | Initial deployment provider | Open |
| [0013](0013-rate-limits-and-scaling.md) | API rate limits and transaction quotas | Accepted (single node) |
| [0014](0014-monitoring-and-alerting.md) | Monitoring and alerting thresholds | Proposed |
