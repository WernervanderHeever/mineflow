# ADR-0014: Monitoring and alerting thresholds

**Status:** Proposed

## Instrumentation in place
- Actuator health, liveness and readiness probes (`/actuator/health/**`), including database and RabbitMQ.
- Prometheus metrics (`/actuator/prometheus`), Micrometer tracing with trace and span IDs in every log line,
  and a correlation ID (`X-Correlation-Id`) that flows from the request into audit events and domain events.

## Proposed alert thresholds
| Signal | Warning | Critical |
|---|---|---|
| API 5xx rate | > 1% over 5 min | > 5% over 5 min |
| p95 latency (synchronous endpoints) | > 500 ms over 10 min | > 2 s over 5 min |
| Outbox rows `PENDING` older than 5 min | > 0 | > 100 |
| Outbox rows `FAILED` | > 0 | — |
| Messages in any `.dlq` queue | > 0 | > 50 |
| Integration runs `FAILED` per integration | 1 | 3 consecutive |
| Database connection pool usage | > 80% | > 95% |
| Health check failing | — | 2 consecutive |

Monthly availability target: 99.9% (about 43 minutes of downtime per month).
