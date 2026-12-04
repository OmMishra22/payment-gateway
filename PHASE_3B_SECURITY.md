# Phase 3B — Authentication and authorization

## Implemented

- Public customer registration and login.
- BCrypt password hashing (work factor 12).
- Signed JWT access tokens with a 15-minute default lifetime.
- Stateless authentication at the public User Service boundary.
- CUSTOMER and ADMIN roles.
- Account ownership checks for profile, balance, payment, and history operations.
- Admin-only user listing, system-balance inspection, and manual deposit.
- Registration DTO prevents clients from setting balances or roles.
- Password hashes are excluded from JSON serialization.

## API

POST /auth/register

\`\`\`json
{
  "name": "Test Customer",
  "email": "customer@example.com",
  "phone": "+91 9000000000",
  "password": "use-a-unique-password-of-12-chars"
}
\`\`\`

Returns 201 Created with accessToken, tokenType, expiresIn (seconds), userId, email, and role.

POST /auth/login

\`\`\`json
{
  "email": "customer@example.com",
  "password": "use-a-unique-password-of-12-chars"
}
\`\`\`

Returns 200 OK with a new token. Invalid credentials return 401.

For /users/**, send Authorization: Bearer <accessToken>. Customers can access only their own profile, balance, and payment history, and can initiate payments only from their own account. Administrators can list users, inspect system balance, and invoke the manual deposit endpoint. Public registration always assigns CUSTOMER.

## Database migration and existing accounts

Back up userdb, then apply securepay-source/mysql/migrations/phase-3b-authentication.sql.

Existing rows receive role CUSTOMER and a NULL password_hash. Legacy users cannot log in until a verified account activation/password-reset flow is implemented. Do not assign shared passwords or permit unverified email-only resets.

Promote an administrator only after out-of-band identity verification, using the commented SQL statement in the migration for that exact account. There is deliberately no public admin-registration endpoint.

## JWT configuration

JWT_SECRET must be Base64-encoded random material containing at least 32 bytes. JWT_EXPIRATION_MS defaults to 900000 ms (15 minutes). The application has a development-only fallback to make local setup straightforward; override it in every non-local environment and never use that fallback in production.

Generate a secret in PowerShell:

\`\`\`powershell
$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
[Convert]::ToBase64String($bytes)
\`\`\`

Set $env:JWT_SECRET before starting Docker Compose.

## Remaining production hardening

This phase is not production certification. Internal service-to-service Basic Auth credentials and the shared internal secret remain configured in the existing microservices and require per-environment secret management and rotation. Manual deposits remain administrative development operations; production deposits must reconcile against verified payment-provider settlement. Legacy account activation, refresh-token rotation/revocation, rate limiting, MFA, audit events, and key rotation remain follow-up work. Never use sample credentials or the development JWT fallback in production.
