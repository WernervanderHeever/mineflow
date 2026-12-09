# ADR-0008: Integration credential management

**Status:** Accepted

## Decision
- Non-secret connector settings live in `integrations.configuration` (JSONB). Secrets (API keys, passwords,
  OAuth client secrets) live only in `integrations.encrypted_credentials`.
- Credentials are encrypted with **AES-256-GCM** (random 96-bit IV per value, 128-bit tag) using a key from
  `MINEFLOW_CREDENTIAL_KEY`. Ciphertexts carry a version prefix (`v1:`) so the key can be rotated by
  re-encrypting under `v2:`.
- Credentials are decrypted only in memory for the duration of a connector call. They are never returned by
  the API (responses only show `hasCredentials`), logged, or placed in events.
- The application refuses to store credentials if no key is configured.

## Next step
In production, load the key from the cloud provider's secrets manager or KMS (envelope encryption), not from a
plain environment variable.
