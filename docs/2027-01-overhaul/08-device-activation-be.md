# Task 08 · BE: device activation (ZB-20)

**Repo:** BE · **Closes:** part of ZB-20 · **Size:** L

## Goal
A phone can be bound to exactly one user through an approver-confirmed activation, with the
device's public key pinned at request time.

## Business context
ZB-20: one phone ↔ one user, bound once. The user enters their user code. The server creates a
short-lived request, which an approver in **Integra** confirms immediately (the approver expects
it). A code is then emailed to the user, and the phone completes the binding with a strong
device key. Full design: [design-auth-device-activation.md](design-auth-device-activation.md)
§3.1–§3.2, §3.6, §4.

## Starting / resulting state
- **Start:** users log in with a password. `users.device_id` holds a hashed random UUID. Users
  have no email.
- **Result:** the activation request, approval, code email and activation endpoints exist, along
  with device administration (list, revoke, admin unlock). Login is not yet switched (Task 09).

## Data requirements
Migrations (records):
- `users.email` (nullable string). Integra's create/update user accepts it (`CreateUserRequest`,
  `UpdateUserRequest`).
- `devices`: `id, user_id, public_key (text, PEM SPKI), key_fingerprint, model, app_version,
  secret_hash?, secret_kind? (pin|pattern), failed_attempts, locked_at?, activated_at,
  revoked_at?, last_seen_at?`.
- `device_activation_requests`: `id, company_id, user_id?, public_key, fingerprint, status
  (pending|approved|denied|expired|used|superseded), code_hash?, code_attempts, approved_by?,
  expires_at, created_at, updated_at`.
- `device_auth_events`: `id, device_id, type, purpose?, ip?, occurred_at`.

Add Eloquent models and factories with useful states (pending, approved, used, revoked,
locked).

## Behavioral requirements
- **Request** (`POST devices/activation-requests`, unauthenticated, `RateLimiter`):
  - validate `userCode` (`user@company`) and `publicKey` (a parseable EC P-256 key, checked with
    `openssl_pkey_get_public`);
  - store a pending request with `expires_at` = now + `config('boreal.activation.request_ttl')`
    (default 10 min);
  - a new request supersedes the user's earlier pending or approved-but-unused ones;
  - respond `{requestId, fingerprint}`. The fingerprint is the first 16 hex characters of
    SHA-256 over the DER public key, grouped by 4.
  - **An unknown user code gets the same response shape**, but the request can never be
    approved (no user enumeration).
- **List** (`GET devices/activation-requests?status=pending`, `AM`): company-scoped. Each entry
  shows user name, user code, model, fingerprint and age. Expired requests are shown as expired.
- **Approve / deny** (`POST devices/activation-requests/{id}/approve|deny`, `AM`):
  - only a pending, non-expired request of the approver's company can be approved;
  - approval generates an 8-digit code with `random_int`, stores its hash, and sends the code
    by email to `users.email`;
  - if the user has no email → `422` with a clear message;
  - the code has **no TTL**: it is single-use, and invalid after 5 wrong attempts or once
    superseded;
  - log the approval to `logs` and as a `device_auth_events` row.
- **Activate** (`POST devices/activate`, unauthenticated, rate-limited):
  `{requestId, code, signature}`.
  - The signature is ECDSA-SHA256 (DER) over `requestId + ":" + code`, verified against the
    request's pinned key with `openssl_verify(…, OPENSSL_ALGO_SHA256)`.
  - On success, in a transaction: create a `devices` row, **revoke the user's previous active
    device**, mark the request `used`, record an `activated` event.
  - Issue a Sanctum session token (expiry per Task 09; use 24 h here).
  - Response: the user resource plus the token.
  - A wrong code increments `code_attempts`. The 5th wrong code → the request is `used` (dead).
- **Devices admin** (`AM`, `I` for read):
  - `GET devices`: per user, the active device with model, activated, last unlock, last seen,
    session valid until, and locked/revoked state;
  - `POST devices/{id}/revoke`: revokes the device and deletes its tokens;
  - `POST devices/{id}/unlock`: clears `locked_at` and `failed_attempts`.
- Mail: a `DeviceActivationCode` Mailable (Hungarian text). The approval request is interactive,
  so send it synchronously, unless Task 16's scheduler-drained queue already exists, in which
  case queue it with `afterCommit()`.
- Code shape: `App\Services\DeviceActivationService`, one FormRequest per endpoint, thin
  controllers.

## API requirements
The endpoints above. All responses use the `{ "data": … }` envelope. This is an **Integra
contract addition** (approval UI, device list); the user coordinates rollout.

## Testing requirements
Pest:
- the happy path end to end (real EC key pair generated in the test with `openssl_pkey_new`);
- an expired request cannot be approved;
- supersede;
- unknown user code → same shape, not approvable;
- cross-company approve → 404;
- no email → 422;
- a wrong code ×5 kills the request;
- a correct code with a **different key's signature** → rejected;
- activation revokes the previous device;
- rate limiting;
- `Mail::fake()` assertions for the code email (sent to the user, code not logged).

## Non-goals
PIN/pattern, unlock, step-up, removing password login (Task 09). Any App work.

## Depends on
Nothing (can start any time; Phase 2 in the order).

## References
`app/Http/Controllers/UserController.php`, `app/Http/Middleware/EnsureTokenIsUsedWithId.php`,
`app/Mail/MasterKeyUsed.php` (existing Mailable style); the design doc.
