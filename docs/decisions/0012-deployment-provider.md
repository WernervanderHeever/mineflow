# ADR-0012: Initial deployment provider

**Status:** Open

## Constraints
- South African customers. Prefer in-country hosting for latency and data-residency comfort (AWS af-south-1
  Cape Town and Azure South Africa North both exist).
- Small team: managed PostgreSQL, managed message broker (or a single RabbitMQ VM), container hosting without
  Kubernetes (spec 4.3), for example AWS ECS Fargate or Azure Container Apps.
- Separate development, staging and production environments; production deploys require approval.

The application is a single stateless container image (see `backend/Dockerfile`) and is portable across these
options. The CI pipeline builds and scans the image; the deploy stage will be added once a provider is chosen.
