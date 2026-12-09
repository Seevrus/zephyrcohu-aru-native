# Task 09 · BE: device unlock, sessions, step-up; retire app passwords (ZB-20)

**Repo:** BE · **Closes:** BE part of ZB-20 · **Size:** L

## Goal
Activated devices authenticate with a key signature plus an app-own PIN or pattern. Sessions are
short-lived and renewed by proof of key possession. Round start and load start require a fresh,
server-checked step-up. Password login remains only for Integra/admin clients, without rotation.

## Business context
[design-auth-device-activation.md](design-auth-device-activation.md) §3.3–§3.7, §4. The system
is not in use, so **old app login is removed outright**; there is no cutover period.

## Starting / resulting state
- **Start:**
  - `login` handles everyone, with the 40-day expiry and the `password` ability;
  - `EnsureTokenIsUsedWithId` checks `X-Device-Id`;
  - Android tokens never expire;
  - `logout` clears `device_id`.
- **Result:**
  - nonce, secret, unlock, refresh, unlock-events and step-up endpoints;
  - device-aware token middleware;
  - a `step-up:{purpose}` middleware on `rounds/start` and `storage/lock_to_user`;
  - password login restricted to `I`/`AM` users, no rotation, longer passwords;
  - `users.device_id` and `EnsureTokenIsUsedWithId` removed.

## Data requirements
- Migration: drop `users.device_id`. Link tokens to devices (`personal_access_tokens.device_id`
  nullable FK, or an equivalent Sanctum-supported approach; check with `search-docs`
  "sanctum").
- Config `boreal.auth`:
  - `session_ttl` 24 h;
  - `max_failed_unlocks` 5;
  - `step_up_ttl` 120 s;
  - `nonce_ttl` 60 s;
  - `offline_unlock_grace` 24 h (informational; the App enforces it).
- Nonces: `Cache::add("nonce:{value}", deviceId, ttl)`, single-use (consumed with
  `Cache::pull`). Confirm the production cache store supports atomic `add` (the `database`/`file`
  drivers do).

## Behavioral requirements
- **`POST auth/nonce`** `{deviceFingerprint}` → `{nonce}`, rate-limited.
- **`POST auth/secret`** `{nonceSignature, kind: pin|pattern, secret, oldSecret?}`:
  - sets or changes `devices.secret_hash`;
  - first set: allowed only right after activation (no secret yet);
  - change: requires `oldSecret`;
  - rules: PIN is 6+ digits; pattern is 5+ distinct dots from 1–9, serialized as digits.
- **`POST auth/unlock`** `{nonceSignature, secret}`:
  - verify the signature against the device key and the secret against `secret_hash`;
  - on failure, increment `failed_attempts`; reaching the max → `locked_at`, all tokens
    deleted, a `locked` event;
  - on success, reset failures, record an `unlock` event, update `last_seen_at`, and issue a new
    session token (deleting the older ones);
  - distinct error codes the App routes on: `401` wrong secret, `423` device locked, `403` device
    revoked.
- **`POST auth/refresh`** `{nonceSignature}` → a new session token. No secret is needed: it's for
  token expiry while the app is already unlocked locally.
- **`POST auth/unlock-events`** `{nonceSignature, events: [{occurredAt, offline: true}]}` →
  records `unlock_offline` events, so offline unlocks show up in the audit.
- **`POST auth/step-up`** `{nonceSignature, secret, purpose: start_round|start_loading}`:
  - the same secret check and lockout as unlock;
  - returns a one-time grant (random token, stored hashed in the cache with `step_up_ttl`,
    bound to the device and purpose).
- **Middleware:**
  - `device` (replaces `EnsureTokenIsUsedWithId`): a token linked to a revoked or locked
    device → 403/423; expired → 401. It updates `last_seen_at` (throttled).
  - `step-up:{purpose}`: requires the header `X-Step-Up: <grant>`, valid, unconsumed, and matching
    the purpose and device; it is consumed atomically.
  - Apply them in `routes/api.php`.
- **Password login (`users/login`):**
  - allowed only for users with an `I` or `AM` role; app-role users → `403` with a message
    pointing to activation;
  - remove the 40-day expiry, the `password` ability and the generated-password-forces-change
    flow;
  - keep the 3-attempt lock and the 1h Integra token.
- **`ChangePasswordRequest`:** 12–64 characters, any printable (was exactly 10 alphanumerics).
  Guard bcrypt's 72-byte limit: validate the byte length, or switch to argon2id after checking
  `config/hashing.php` and `search-docs` "hashing". Keep the "not one of the last 10" rule.
  `create_user` returns a generated password only for `I`/`AM` users.
- **Remove** the `X-Device-Id` handling everywhere, and the device clearing in `users/logout`
  (logout becomes "delete the current token").

## API requirements
The new endpoints above. `rounds/start` and `storage/lock_to_user` now require `X-Step-Up`.
The login contract changes for Integra (no `password` ability, longer passwords).

## Testing requirements
Pest:
- nonce single-use and expiry;
- a signature from the wrong key → 401;
- unlock success and failure counting;
- lock at 5 → tokens gone, 423;
- a revoked device's token → 403;
- refresh works with a signature only;
- step-up grant: single-use, purpose-bound, device-bound, expiring;
- `rounds/start` without or with a stale grant → rejected;
- app-role password login → 403;
- `I` password login works and no longer expires the password;
- password length rules, including a 64-char multibyte case vs bcrypt;
- offline unlock events recorded.

Update existing tests that relied on `X-Device-Id` or the old login.

## Non-goals
App work (Tasks 10–12). Key attestation or Play Integrity (later hardening).

## Depends on
Task 08.

## References
`app/Http/Controllers/UserController.php`, `app/Http/Requests/LoginRequest.php`,
`ChangePasswordRequest.php`, `app/Http/Middleware/EnsureTokenIsUsedWithId.php`, `app/Http/Kernel.php`,
`routes/api.php`; the design doc.
