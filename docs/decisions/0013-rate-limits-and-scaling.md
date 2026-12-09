# ADR-0013: API rate limits and transaction quotas

**Status:** Accepted for a single instance. Proposed for horizontal scaling.

## Decision
- A fixed-window limiter applies to `/api/**`: 600 requests per minute per organisation (authenticated) or per
  client address (anonymous), configurable with `MINEFLOW_RATE_LIMIT_PER_MINUTE`. Exceeding it returns 429 with
  `Retry-After`.
- Request size limits: 10 MB uploads, 500 lines per order, delivery, receipt or invoice.
- Commercial transaction quotas per subscription package are not enforced yet. They belong in billing, not in
  the request path.

## Before running more than one instance
- Move the limiter state to Redis (the specification's "Redis if required").
- Add a distributed lock (for example ShedLock) to the integration scheduler. The outbox relay is already
  multi-instance safe through `SKIP LOCKED`.
