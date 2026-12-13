# ZB-20 · Device activation & PIN/pattern unlock: design

_Status: **decided in review (draft 2)**. A few defaults are marked _(default)_. Overrule them
if needed; otherwise they stand. Updated 2026-12-07._

## 1. Requirements (from ZB-20 + review)

| # | Requirement |
|---|-------------|
| R1 | No forced password rotation |
| R2 | The day-to-day check is an **app-own** PIN or drawn pattern (**the user's choice**), never the phone's system lock, which family members may know |
| R3 | It stays visible when a user is "logged in" / active |
| R4 | 1 phone ↔ 1 user, bound once |
| R5 | Activation: user code → request → **an approver in Integra** approves → the user gets a code, by email or from the approver in person → the phone completes the binding |
| R6 | A strong key from the phone to the server |
| R7 | Step-up: PIN/pattern again before round start and load start |
| R8 | Offline and online unlock **feel identical**. A correct PIN never results in a frozen screen; at most a loading indicator where a server answer is really needed. |
| R9 | Recovery for lost, replaced or reset phones |
| R10 | Integra keeps password login: no rotation, **longer passwords allowed** |

Context: the system is not in use, so **no cutover**. Password login for app users is removed
outright, and every existing app user activates once.

## 2. Today (what gets replaced)

- `UserController::login`: `user@company` + password; 3 failures → `429`; a 40-day password
  lifetime (`$password_max_lifetime`), after which the token gets only the `password` ability.
  Passwords must match `/^([\dA-Za-z]){10}$/` (exactly 10 alphanumerics) in
  `ChangePasswordRequest`.
- Device binding: a random UUID in `X-Device-Id`, hashed into `users.device_id` at login and
  cleared at logout. It is checked by `EnsureTokenIsUsedWithId`.
- Android tokens never expire. Integra tokens expire after 1h.
- **Every round end → logout → login** (Task 08b exit sequence, Task 10
  `consumePendingResetAfterPrint`).
- App: `LoginScreen`, `ChangePasswordScreen`, `AppLockedScreen`, `UserRepository.login/logout/
  changePassword`, and `UserSessionStore` (`deviceId`, `StoredToken`).

## 3. Design overview

```
                    ┌──────────── once per phone ────────────┐   ┌──── daily use ─────┐
Integra creates  →  App: user code → key pair → request  →  Integra approver sees request,
user (with email)   (pending, TTL)                         compares fingerprint, approves
                                                     → code to user (email or shown; no TTL, single use,
                                                       bound to the request's public key)
                    App: enter code + signature → device bound, token issued
                    App: choose PIN or pattern, set + confirm → stored on server + locally
                                                                  ┌─────────────────────────┐
                                                                  │ unlock: local check →   │
                                                                  │ continue immediately;   │
                                                                  │ server confirm/refresh  │
                                                                  │ in background           │
                                                                  │ step-up: server check   │
                                                                  │ (round start, load)     │
                                                                  └─────────────────────────┘
```

### 3.1 Device key
At activation the App generates an **EC P-256 key pair in Android Keystore** (non-exportable;
StrongBox when available, otherwise TEE). The public key (SPKI/PEM) is sent to the server. The
device proves itself by **signing server-issued nonces** (`SHA256withECDSA`, DER). The BE
verifies with PHP's built-in `openssl_verify(..., OPENSSL_ALGO_SHA256)`, **so no new
dependency**. Key attestation and Play Integrity are left for a later hardening task.

The key is lost on uninstall or factory reset, which means re-activation. Exclude the
session DataStore from Android Auto Backup, so that a restored token never comes back without its
key.

### 3.2 Activation (approval in Integra)

1. **User exists.** Integra creates the user (`AM`), optionally with an **email** (new
   `users.email` column). The user has no active device, i.e. is "not activated". Existing users are all "not
   activated" after deployment.
2. **Request** `POST devices/activation-requests` (unauthenticated, rate-limited):
   `{userCode: "user@company", publicKey, deviceModel, appVersion}`.
   - The BE stores a pending request with **TTL 10 min** _(default; the ticket's 5 min is tight,
     and the review allows a slightly higher value)_.
   - A new request supersedes the user's previous pending one.
   - The response carries `{requestId, fingerprint}`. The fingerprint is the first 16 hex
     characters of SHA-256(public key), grouped like `4F2A-91C0-…`. The App displays it.
   - Unknown user codes return the **same** response shape (no user enumeration), but no request
     is ever approvable.
3. **Approve** (Integra, `AM`):
   - `GET devices/activation-requests?status=pending` lists user, model, fingerprint and age.
     There are only a handful per company, so the approver finds it at once.
   - The approver checks the fingerprint with the user (in person or by phone).
   - `POST devices/activation-requests/{id}/approve` or `/deny`.
4. **Code delivery.** On approval the BE generates an **8-digit code** and stores only its
   hash. The approver chooses how the user gets it:
   - **email:** sent to the user's address and not shown to the approver. A mistaken approval of
     a stranger's phone then gives the stranger nothing;
   - **display:** returned once in the approve response, to be shown to the user in person. The
     approver is responsible for handing it to the right person.

   If email can't be done (no address, or sending fails), the approval answers as display.
   **The code has no TTL.** It is single-use and only works
   with a signature from the request's key, so an intercepted code is useless. It is invalidated
   by use, by a newer request, or by 5 wrong entries.
5. **Activate** `POST devices/activate` `{requestId, code, signature(requestId‖code)}`:
   - the BE verifies the code hash, the attempt count and the signature against the pinned key;
   - it creates a `devices` row and revokes any previous device of the user (1 ↔ 1);
   - it returns a session token (§3.4).

   The App persists the request ID and key alias (a record), so the user can close the app while
   waiting for the code and resume later.
6. **Choose secret.** A setup screen offers **PIN** (minimum 6 digits) or **pattern** (3×3,
   minimum 5 dots), each with set and confirm steps. A pattern serializes to its dot sequence, so
   the backend treats both the same way.
   - `POST auth/secret` (signed) stores `devices.secret_hash` (Laravel `Hash`).
   - The App stores a **local verifier** (§3.3).

   Changing the secret later (Settings) uses the same endpoint plus the old secret.

### 3.3 Unlock: same feel offline and online (R8)

**Local verifier:** HMAC-SHA256 over `salt‖secret`, with a non-exportable **Keystore HMAC
key**. It is stored in the session DataStore (a record). Because the HMAC key never leaves secure
hardware, the verifier can't be brute-forced off the device.

**Flow:**
1. The user enters a PIN or pattern → **local check (instant)**.
2. On success **the App continues at once**. Nothing waits on the network.
3. In the background, if online: `POST auth/unlock {nonceSignature, secret}`. The BE verifies the
   signature and the secret hash, records an `unlock` event, and returns a **fresh session token**.
   If offline: the unlock is queued (record) with its timestamp and sent as soon as the phone is
   online again (`unlock_offline` event).
4. **Grace:** a local-only unlock is allowed only if the last *server-confirmed* unlock or token
   refresh is **< 24 h** old. The review says phones aren't expected to be offline for more than
   a day. Past that, unlock needs a connection, and the screen says so.
5. **Never frozen:** any call that needs a token while the background refresh is still in flight
   waits on a **single-flight refresh** (a Mutex in the OkHttp `Authenticator`/interceptor). The
   screen making the call shows its normal loading indicator. The unlock screen itself never
   blocks after a correct entry.
6. **The rare server disagreement** (the secret was changed elsewhere, the device was revoked or
   locked) is handled by the background result: the App routes to Unlock with an online-required
   message, to Activation (revoked), or to a "device locked, contact admin" screen.

**Attempts** _(revised 2026-12-13)_**:**
- From the 5th wrong entry in a row the next one has to wait: 30 s, 1 min, 5 min, then 15 min each.
  The phone and the server use the same schedule.
- Locally, 20 wrong entries turn the local verifier off until a server-confirmed unlock.
- On the server, 20 consecutive failures lock the device (`devices.locked_at`). An admin unlocks it
  in Integra, or the user activates again.

**Idle re-lock:** after **15 min** in the background _(default)_, and at every cold start.

### 3.4 Session token (T2)
- Sanctum tokens get `expires_at` = **24 h** _(default, matching the grace window)_. Each token
  is tied to a device (a new `device_id` FK on `personal_access_tokens`, or token abilities plus
  a lookup; settle this in the task).
- A token is issued by `activate`, `auth/unlock`, and `auth/refresh`. `auth/refresh` takes a
  nonce signature only and is used when the token expires while the app is already unlocked.
  Every issuance requires **proof of key possession**, so a stolen token alone dies within a day.
- A middleware (replacing `EnsureTokenIsUsedWithId`) rejects tokens of revoked or locked devices
  with distinct codes the App can route on.
- The existing daily `sanctum:prune-expired` schedule already cleans up expired tokens.

- **Two sessions side by side:** a phone session (app abilities `A`, `L1`, `L2`, `NP`) and an
  office password session (`I`, `AM`) are independent. Neither blocks, ends or can stand in for
  the other.

### 3.5 Step-up (R7)
- Round start (`rounds/start`) and load start (`storage/lock_to_user`) open a **step-up dialog**
  for the PIN or pattern. Both operations are online-only already.
- `POST auth/step-up {purpose, nonceSignature, secret}` → a **one-time grant valid for 2 min**,
  bound to the device and purpose. It is sent as a header on the operation and enforced by a
  `step-up:{purpose}` route middleware.
- The secret is **checked by the server** here, never only locally.
- A loading indicator shows while the step-up and the operation run, as one continuous action
  for the user.

### 3.6 "Who is active" (R3)
`device_auth_events` (activated, unlock, unlock_offline, refresh, step_up, failed, locked,
revoked) plus `devices.last_seen_at` and the current token expiry. `GET devices` (`AM`/`I`) shows
Integra per user: device model, activated at, last unlock, last activity, session valid until,
and locked/revoked state. "Logged in" now means **"has an unexpired session token"**, and the
event log shows when the user actually unlocked.

### 3.7 Integra passwords (R1, R10)
- Password login stays for **`I`/`AM` clients without a device**. App-role users can no longer log
  in with a password.
- Remove the 40-day expiry and the `password` ability flow.
- Relax `ChangePasswordRequest` from exactly 10 alphanumerics to **12–64 characters, any
  printable** _(default)_. Mind bcrypt's 72-byte input limit: either validate the byte length,
  or switch the hashing driver to argon2id. Check `config/hashing.php` and `search-docs` in the
  task.
- Keep the "not one of the last 10 passwords" rule. `create_user` keeps returning a generated
  password only for `I`/`AM` users.

## 4. Backend changes

**Schema** (records, real migrations):
- `users.email` (nullable), `users.device_id` **dropped**.
- `devices`: `id, user_id, public_key, key_fingerprint, model, app_version, secret_hash,
  secret_kind (pin|pattern), failed_attempts, locked_at, activated_at, revoked_at, last_seen_at`.
  One active device per user is enforced in the service inside a transaction.
- `device_activation_requests`: `id, company_id, user_id?, public_key, fingerprint, status
  (pending|approved|denied|expired|used|superseded), code_hash, code_attempts, approved_by,
  delivery (email|display), expires_at, created_at`.
- `device_auth_events`, as in §3.6.
- Nonces: single-use with a short TTL. Laravel's `Cache::add` (atomic) on the configured cache
  store is enough; no new table is needed.

**Code shape** (Laravel conventions; `app/Services` approved):
- `DeviceActivationService` and `DeviceAuthService` (signature verification, secret checks,
  lockout, token issuance).
- One FormRequest per endpoint.
- A `Mailable` for the code. Activation is a synchronous, interactive flow, so the email is sent
  synchronously, or through the scheduler-drained database queue if ZB-23's queue already exists.
  Choose in the task; a minute of delay is acceptable to the approver.
- `RateLimiter` on the unauthenticated endpoints.

**Endpoints:**

| Method | Path | Auth |
|--------|------|------|
| POST | `devices/activation-requests` | none (rate-limited) |
| GET | `devices/activation-requests` | `AM` |
| POST | `devices/activation-requests/{id}/approve`, `/deny` | `AM` |
| POST | `devices/activate` | none (code + signature) |
| POST | `auth/nonce` | device-signed context or none (rate-limited) |
| POST | `auth/secret`, `auth/unlock`, `auth/refresh`, `auth/step-up`, `auth/unlock-events` | signature (+ token where valid) |
| GET | `devices` | `AM`, `I` |
| POST | `devices/{id}/revoke`, `devices/{id}/unlock` | `AM` |

**Removed:** password login for app roles, `users/logout` device clearing,
`EnsureTokenIsUsedWithId`, the password-expiry branch, and the `password` ability.

## 5. App changes

- **Removed:** `LoginScreen`, `ChangePasswordScreen`, `AppLockedScreen` (replaced by a
  "device locked" state), the device-ID UUID, and `UserRepository.login/changePassword`. **The
  round end no longer logs out**: Task 08b's exit sequence keeps only the local resets, and Task
  10's `isPendingResetAfterPrint` consumer drops its logout half.
- **New:**
  - a Keystore key manager (an interface plus implementation, unit-testable with a fake);
  - screens: Activation (user code → fingerprint + waiting → code entry), Secret setup (choose
    PIN/pattern → set → confirm), Unlock, a Step-up dialog, Device locked, and Change secret in
    Settings;
  - a reusable **3×3 pattern-lock Compose component**, written in-house (no new library).
- **Session store** (a record): key aliases, local verifier and salt, token + expiry,
  last-server-confirmed time, failed local attempts, and the queued offline unlock events.
  Excluded from Auto Backup.
- **Networking:** a single-flight token refresh, and routing on the BE's distinct
  revoked/locked/expired codes.
- **MainViewModel:** replace the check-token/password-expiry gating with an
  "activated → unlocked" gate.

## 6. Testing focus
- **BE:**
  - activation happy path;
  - an expired request, and a superseded request;
  - a wrong code ×5 → invalidated;
  - a correct code with a **wrong key's signature** → rejected;
  - nonce replay → rejected;
  - unlock lockout after 5 failures;
  - step-up grant single-use, purpose-bound, expiring;
  - tokens of a revoked device → rejected;
  - Integra password login unaffected; an app-role password login → rejected.
- **App:**
  - local verifier with a fake keystore;
  - grace-window boundaries;
  - single-flight refresh (concurrent 401s → one refresh);
  - the unlock screen never waits on the network (test with a suspended fake API);
  - pattern serialization;
  - step-up dialog states.

## 7. Tasks
Implemented by Tasks 08–12 (see `00-overview.md`). The task files are authoritative where they
refine this design.
