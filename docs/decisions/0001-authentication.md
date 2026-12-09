# ADR-0001: Authentication provider and identity lifecycle

**Status:** Accepted

## Decision
MineFlow issues its own OAuth2 bearer tokens for the MVP:

- **Access tokens:** HS256-signed JWTs, 15 minutes, scoped to one organisation. Claims: `sub` (user),
  `tid` (organisation), `otype` (organisation type), `roles`, `email`. The backend runs as a standard
  Spring Security OAuth2 resource server.
- **Refresh tokens:** opaque random 256-bit values, 7 days, stored only as SHA-256 hashes. They rotate on every
  use; presenting a revoked token revokes every refresh token of that user (theft detection).
- **Passwords:** BCrypt (cost 12), 12–128 characters. Unknown accounts take the same time to reject as wrong
  passwords.
- **Lifecycle:** organisations self-register as `PENDING` and cannot sign in until a platform administrator
  activates them. Users are global (one login) and join organisations through memberships (`tenant_users`), one
  row per role. A user in several organisations chooses one at login. Suspending a membership revokes its
  refresh tokens; the access token expires within 15 minutes.

## Why
Standards-based token handling without a dependency on an external identity provider before there is a
customer. The resource-server design means moving to an external OIDC provider (Keycloak, Entra ID, Auth0) only
replaces the `JwtDecoder` and the login endpoint, not the authorisation code.

## Revisit when
An enterprise customer requires SSO or MFA, or several services need to validate tokens (then move to
asymmetric RS256/ES256 keys with a JWKS endpoint or an external IdP).
