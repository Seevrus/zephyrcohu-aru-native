# Task 08 · BE: device activation (ZB-20)

**Repo:** BE · **Closes:** part of ZB-20 · **Size:** L

## Goal
A phone can be bound to exactly one user through an approver-confirmed activation, with the
device's public key pinned at request time.

## Business context
ZB-20: one phone ↔ one user, bound once. The user enters their user code. The server creates a
short-lived request, which an approver in **Integra** confirms immediately (the approver expects
it). The user then gets a code, by email or from the approver in person (the approver chooses),
and the phone completes the binding with a strong device key. Full design: [design-auth-device-activation.md](design-auth-device-activation.md)
§3.1–§3.2, §3.6, §4.

## Starting / resulting state
- **Start:** users log in with a password. `users.device_id` holds a hashed random UUID. Users
  have no email.
- **Result:** the activation request, approval, code delivery and activation endpoints exist, along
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
  delivery? (email|display), expires_at, created_at, updated_at`.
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
  shows user name, user code, model, fingerprint, age and `hasEmail` (so Integra can offer or
  disable the email choice). Expired requests are shown as expired.
- **Approve / deny** (`POST devices/activation-requests/{id}/approve|deny`, `AM`):
  - only a pending, non-expired request of the approver's company can be approved;
  - approve takes `delivery` (required, `email|display`): the approver chooses;
  - approval generates an 8-digit code with `random_int` and stores only its hash;
  - `email`: the code is sent to `users.email` and is **not** in the response →
    `{delivery: "email"}`;
  - `display`: nothing is sent, and the response carries the code once, to be shown to the user
    in person → `{delivery: "display", code}`;
  - if `email` was chosen but can't be done (the user has no address, or sending fails), the
    approval still succeeds and answers as `display`. The response always says what actually
    happened, and that is what `delivery` stores;
  - the plain code is never stored or logged. If the approver loses it, the user makes a new
    request;
  - the code has **no TTL**: it is single-use, and invalid after 5 wrong attempts or once
    superseded;
  - log the approval to `logs`, including the delivery. There is no `device_auth_events` row:
    no device exists yet.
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
- `display` returns the code and sends no mail; `email` sends it and doesn't return it;
- `email` with no address, or with a failing mailer → approved, code returned as `display`;
- the returned code activates the phone, and is stored only as a hash;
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

## Status

✅ Done 2026-12-11 (BE, not committed yet). Whole Pest suite green (164 tests).

### Contract (for Integra and Task 10)

| Method | Path | Auth | Body → response |
|---|---|---|---|
| POST | `devices/activation-requests` | none, 5/min per IP | `{userCode, publicKey (PEM), deviceModel, appVersion}` → `201 {data: {requestId, fingerprint}}` |
| GET | `devices/activation-requests?status=` | `AM` | `{data: [{id, status, name, userName, userCode, deviceModel, appVersion, fingerprint, hasEmail, delivery, createdAt, ageSeconds, expiresAt}]}` |
| POST | `devices/activation-requests/{id}/approve` | `AM` | `{delivery: email\|display}` → `{data: {delivery, code?}}` |
| POST | `devices/activation-requests/{id}/deny` | `AM` | `{data: <request>}` |
| POST | `devices/activate` | none, 10/min per IP | `{requestId, code, signature (base64 DER over "requestId:code")}` → `{data: <user + token>}` |
| GET | `devices` | `AM`, `I` | `{data: [{userId, userName, name, device \| null}]}` |
| POST | `devices/{id}/revoke`, `devices/{id}/unlock` | `AM` | `{data: <device>}` |

`device`: `{id, model, appVersion, fingerprint, activatedAt, lastUnlockAt, lastSeenAt,
sessionValidUntil, lockedAt, revokedAt}`.

Errors of `devices/activate` (the body has `reason`):

| Status | `reason` | Meaning |
|---|---|---|
| 404 | – | unknown request id |
| 401 | – | the signature doesn't match the request's key; no attempt is used up |
| 409 | `not_approved` | no decision yet |
| 422 | `invalid_code` | wrong code, with `attemptsLeft` (a malformed body is a normal validation 422) |
| 410 | `expired`, `denied`, `superseded`, `used`, `attempts_exhausted` | the request is dead: start over |

Approving or denying a request that is no longer pending → `409` (`reason` is its status).

### Decisions made while implementing (approved with the plan)

- The signature is checked before the code, so a stranger can't burn someone's attempts.
- Activation clears `users.device_id` and deletes the user's never-expiring tokens, so that the
  new token isn't rejected by `EnsureTokenIsUsedWithId`. Expiring (Integra) tokens are kept.
- `personal_access_tokens.device_id` was added here, not in Task 09.
- Requests store `device_model` and `app_version`; `company_id` and `user_id` are null for an
  unknown user code.
- `expired` is computed on read; no scheduled job.
- Every `token.expiresAt` the API sends (`login`, `check-token`, `users/password`, `devices/activate`) is
  ISO-8601 UTC, for Integra and the App alike. `UserResource` formats it; a parameter is a date, not a
  string. Integra used to get `Y-m-d H:i:s` in server time.
- Retention (added after review): `devices:prune-records`, daily, deletes activation requests
  older than 30 days and auth events older than 13 months. Approved requests are kept, as their
  code is valid until used.
- `phpunit.xml` set the old `CACHE_DRIVER`; it is `CACHE_STORE` now, so tests no longer use the
  file cache.

### Separate sessions (added after review)

A user with both app and office roles can have a phone session and an office session side by side:

- the phone token gets only `A`, `L1`, `L2`, `NP`;
- password login, password change and logout leave the phone's token alone, and a phone logout
  leaves the office session alone;
- `check-token` reports the phone token's real expiry;
- pairing no longer resets the failed password attempts.

Restricting **password** tokens to `I`/`AM` is Task 09: the old app login still needs `A`.

### Deployment

`MAIL_FROM_ADDRESS` and a real `MAIL_MAILER` must be set on the server. If sending fails, the
approval still succeeds and shows the code.
