# ADR-0006: Outbox and message-consumer implementation

**Status:** Accepted

## Decision
- **Transactional outbox:** `DomainEventPublisher` inserts events into `outbox_events` inside the business
  transaction (propagation `MANDATORY`, so an event cannot be written outside one).
- **Relay:** `OutboxRelay` polls every second, locks a batch with `FOR UPDATE SKIP LOCKED` (safe with several
  instances), publishes to the durable topic exchange `mineflow.events` with the event type as routing key, and
  marks rows `PUBLISHED`. Failures back off exponentially (up to 5 minutes) and become `FAILED` after 10
  attempts.
- **Envelope:** `eventId, eventType, eventVersion, tenantId, aggregateType, aggregateId, correlationId,
  occurredAt, payload`. Payloads carry identifiers and display values only, never personal or secret data.
  Additive changes keep the version; breaking changes bump `eventVersion`.
- **Consumers** are idempotent through `processed_messages (consumer, event_id)` in the same transaction as
  their work. Messages are acknowledged after success only. Listener retry is 4 attempts with backoff; then
  the message is dead-lettered to `<queue>.dlq` (no infinite loops). Unparseable messages go to the DLQ
  immediately.
- **Delivery semantics:** at-least-once publish, effectively-once processing.

## Revisit when
Event volume makes polling expensive (move to logical decoding/Debezium), or other services consume events
(publish a schema catalogue).
