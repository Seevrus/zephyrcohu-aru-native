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

**Already in place from Task 08** (see its Status): `devices`, `device_auth_events`,
`personal_access_tokens.device_id` and `config/boreal.php` (`session.ttl`, in minutes; reuse or
rename it for `session_ttl`). `DeviceAuthEventType` has `activated`, `unlock` and `revoked`; add
the others here.

## Behavioral requirements
- **Two sessions side by side** (decided 2026-12-11): a user has at most one phone session and one
  office (password) session. Neither blocks or ends the other, and the way you sign in decides
  what the token can do:

  | Sign-in | Token abilities | A new token replaces |
  |---|---|---|
  | Paired phone (`activate`, `unlock`, `refresh`) | the user's `A`, `L1`, `L2`, `NP` | that device's tokens only |
  | Password (`users/login`, `users/password`) | the user's `I`, `AM` | password tokens only |

  Wherever this file says a new token deletes "the older ones", it means that device's. Use
  `DeviceActivationService::APP_ABILITIES`. Test a user with both `A` and `I`.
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

## Definition of done: nothing of the old app login is left
The system is deployed in the off season with no phone logged in the old way, so none of this
needs a transition. Tick each item; the list was taken from the code on 2026-12-11.

- [x] `UserController::check_token`: remove `$isAndroidToken` and its `=> null` arm, leaving two
      cases: a device token (its `expires_at`) and a password token.
- [x] `UserController::login`: remove the `X-Device-Id` read, the `423` "different device" check,
      the `users.device_id` binding and the never-expiring (`null` expiry) branch.
- [x] `UserController::logout`: remove `$sender->device_id = null`.
- [x] `DeviceActivationService::pair`: remove the old-binding cleanup (deleting never-expiring
      tokens, clearing `users.device_id`), and the test "gives a working token to a user who was
      bound the old way" in `ActivateDeviceTest`.
- [x] Delete `app/Http/Middleware/EnsureTokenIsUsedWithId.php` and its registration in
      `app/Http/Kernel.php`.
- [x] `users.device_id`: drop by migration; remove from `User` fillable, `UserFactory` and the
      assertions in `CreateUserTest`.
- [x] `StoreController` `view_store` debug log: log the token's `device_id` instead of the
      `X-Device-Id` header, and update `StoreControllerTest`.
- [x] No match is left for `X-Device-Id`, `isAndroidToken`, `EnsureTokenIsUsedWithId` or the
      `users.device_id` column in `app/`, `routes/` and `tests/` (old migrations stay;
      `device_id` on tokens and auth events is the new link and stays).

## Non-goals
App work (Tasks 10–12). Key attestation or Play Integrity (later hardening).

## Depends on
Task 08.

## References
`app/Http/Controllers/UserController.php`, `app/Http/Requests/LoginRequest.php`,
`ChangePasswordRequest.php`, `app/Http/Middleware/EnsureTokenIsUsedWithId.php`, `app/Http/Kernel.php`,
`routes/api.php`; the design doc.

## Status

✅ Done 2026-12-12. Whole Pest suite green (241 tests), concurrency group
green (7). Every item of the Definition of done is ticked; the only mention of `X-Device-Id` left
is the test that proves it is ignored.

### Contract (for Tasks 10–12 and Integra)

All under `/api/auth`, rate-limited to 30/min per IP. The signed string is the **nonce** (base64
DER, `SHA256withECDSA`); a nonce is single-use and valid 60 s. Refusals are
`{message, reason, ...}`.

| Path | Auth | Body | Success |
|---|---|---|---|
| `POST auth/nonce` | none | – | `{data:{nonce, expiresIn}}` |
| `POST auth/unlock` | none | `{deviceFingerprint, nonce, nonceSignature, secret}` | `{data:<user + token>}` (as `devices/activate`) |
| `POST auth/refresh` | none | `{deviceFingerprint, nonce, nonceSignature}` | `{data:<user + token>}` |
| `POST auth/secret` | phone token | `{nonce, nonceSignature, kind: pin\|pattern, secret, oldSecret?}` | `{data:{kind}}` |
| `POST auth/step-up` | phone token | `{nonce, nonceSignature, secret, purpose: start_round\|start_loading}` | `{data:{grant, expiresIn}}` (120 s) |
| `POST auth/unlock-events` | phone token | `{events:[{occurredAt}]}` (1–50, not in the future) | `204` |

`deviceFingerprint` is the one `devices/activation-requests` returned. Secrets: PIN 6–32 digits;
pattern 5–9 distinct dots `1`–`9` in drawing order.

Refusals the App routes on:

| Status | `reason` | When |
|---|---|---|
| 401 | `invalid_signature` | bad signature, unknown phone, or a nonce that is unknown, used or expired (all alike) |
| 401 | `invalid_secret` + `attemptsLeft` | wrong secret (also a wrong `oldSecret`) |
| 423 | `device_locked` | the 5th wrong secret, or already locked; an admin unlocks in Integra |
| 403 | `device_revoked` | the phone was revoked: start activation over |
| 409 | `secret_not_set` | unlock/step-up before the first secret |
| 409 | `secret_already_set` | `auth/secret` without `oldSecret` on a phone that has one |
| 403 | `step_up_required` | `rounds/start` or `storage/lock_to_user` without a valid `X-Step-Up` |
| 422 | – | validation (secret format, `occurredAt`, …) |

Wrong secrets of any kind (unlock, step-up, old secret) share one counter; success resets it.
Locking deletes the phone's tokens, as revoking does, so **a phone whose session was ended sees a
plain 401 on its next call. It then asks `auth/refresh` (or `auth/unlock`), which answers
`403 device_revoked` / `423 device_locked`.** The `device` middleware also rejects a surviving token
with the same two codes.

Passwords (Integra): 16–64 characters, any printable character including spaces, at most 72 bytes
(bcrypt would silently cut more); no expiry; a generated password (16 characters, only for `I`/`AM`
users) works as it is. A user with no `I`/`AM` role gets the same 401 as an unknown user, and
their failed tries are not counted. Every token expiry is ISO-8601 UTC.

### Decisions made while implementing (approved with the plan)

- A nonce is only a challenge: the phone says who it is with `deviceFingerprint`. Endpoints used
  while a session exists use the token to find the phone, and still need the signature
  (`secret`, `step-up`).
- Nonces and step-up grants are in the cache (no tables). The server's `CACHE_STORE` must be
  `file` (the default) or `database`, never `array`. Single use is `Cache::add` on a `used` marker.
  A step-up grant is used up by the middleware, so a request that then fails validation needs a new
  step-up.
- `users/password` needs `I`/`AM`, so a phone token cannot change an A+I user's office password.
- `change_password` used to hand out a token that never expired while reporting 25 h; it is the
  same 1 h token as login now.
- `lastUnlockAt` in `GET devices` counts offline unlocks too.
- The `device` middleware notes `last_seen_at` at most every 5 minutes.
- `DeviceActivationException` became `DeviceException` (used by both services).

### Not done here

- Adding `I`/`AM` to an existing app user (`users/roles`) does not create a password: an admin sets
  one with `users/password` and `userName`.
- No breach-list check for passwords (`Password::uncompromised()` needs an outbound call).
- Single use of a grant under truly parallel requests rests on the atomic `Cache::add` of the
  file store; the tests check it sequentially and the lockout counting in parallel.
