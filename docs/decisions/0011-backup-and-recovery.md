# ADR-0011: Backup and disaster recovery

**Status:** Open. Must be decided together with ADR-0012.

## Proposed targets
- RPO 15 minutes, RTO 4 hours for the MVP pilot.
- Managed PostgreSQL with point-in-time recovery and daily snapshots retained for 35 days, plus one copy in a
  second region.
- Object storage with versioning enabled.
- RabbitMQ holds no system of record: the outbox in PostgreSQL can republish events after a broker loss.
- A documented restore procedure, tested quarterly by restoring into staging and running the end-to-end
  workflow test.
