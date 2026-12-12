# Task 10 · App: device key, activation and PIN/pattern setup (ZB-20)

**Repo:** App · **Closes:** part of ZB-20 · **Size:** L

## Goal
A fresh install activates the phone for a user and sets up the user's own PIN or pattern.

## Business context
[design-auth-device-activation.md](design-auth-device-activation.md) §3.1–§3.2. The approver
works in Integra and expects the request. The code arrives by email or is shown by the approver
in person, so the screen's copy must not assume email. It has no TTL, so the user may close the
app and come back.

## Starting / resulting state
- **Start:** `LoginScreen` → `UserRepository.login` with a random UUID `deviceId`.
  `UserSessionStore` holds `deviceId` and `StoredToken`.
- **Result:**
  - a `DeviceKeyManager`;
  - the activation screens (user code → waiting with fingerprint → code entry) and secret setup
    (choose PIN or pattern → set → confirm);
  - a successful activation leaves the app unlocked, with a session token.

  The old login screen is still present until Task 11 removes it, but it is no longer the
  entry route for an unactivated app.

## Data requirements
- `DeviceKeyManager` (an interface plus a Keystore implementation):
  - `generateKeyPair()`: EC P-256, `PURPOSE_SIGN`, SHA-256, StrongBox if available with a
    fallback to TEE;
  - `publicKeyPem()`, `sign(bytes): ByteArray` (DER), `fingerprint()`, `deleteKeys()`;
  - also `generateHmacKey()` and `hmac(bytes)`, used by Task 11's local verifier.
- Session store (a **record**, DataStore, **excluded from Auto Backup** via
  `data_extraction_rules.xml`/`backup_rules.xml`):
  - `activationRequestId`, `activationState` (`none|requested|activated`), key aliases;
  - `token`, `tokenExpiresAt`, `lastServerConfirmedAt`;
  - `secretKind`, `localVerifier`, `verifierSalt`, `failedLocalAttempts`;
  - `pendingOfflineUnlocks`.

  Remove `deviceId`.

## Behavioral requirements
- App start with no activation → the Activation screen.
  - **Step 1:** a user-code input ("felhasználó@cégkód"). Submit generates the key pair and calls
    `POST devices/activation-requests`, then persists `requestId`.
  - **Step 2:** a waiting card that shows the **fingerprint** prominently ("Diktálja be a
    jóváhagyónak: 4F2A-91C0-…") and the code input. A "new request" action regenerates the key
    and request (the old one is superseded).
  - **Step 3:** code entry signs `requestId:code` and calls `POST devices/activate`, then stores
    the token.
- After activation → Secret setup:
  - choose PIN or pattern;
  - enter it, then confirm it; a mismatch restarts the entry;
  - `POST auth/secret`, then store the local verifier:
    `HMAC(hmacKey, salt || serializedSecret)`.
- Process death at any step resumes at that step (from the record store).
- Errors mapped to Hungarian messages: invalid code, attempts exhausted (→ back to step 1),
  request expired or denied, offline.
- **Pattern component:** a reusable 3×3 Compose `PatternLock`, written in-house (no library).
  - Drag across dots; dots are visited at most once; the line follows the finger; a minimum of 5
    dots.
  - It serializes to digits `1`–`9` in visit order.
  - Accessible fallback: the dots are also tappable in sequence.
- **PIN component:** a numeric keypad with masked dots, minimum 6 digits.

## API requirements
`POST devices/activation-requests`, `POST devices/activate`, `POST auth/nonce`,
`POST auth/secret` (Tasks 08–09). DTOs in `api/dto` and mappers in `data/mapper`.

## UI/UX notes
Reuse `BorealTextInput`, `BorealButton`, `InfoCard`, `ErrorCard` and `LoadingIndicator`. All
copy is Hungarian, in `strings.xml`. The `PatternLock` and PIN pad are new components in
`ui/components`, styled with `BorealColors`.

## Testing requirements
- Unit tests with a fake `DeviceKeyManager`:
  - the activation state machine, including resume after process death;
  - "new request" supersede;
  - error mapping;
  - local-verifier creation.
- `PatternLock` unit and instrumented tests: serialization, no revisits, minimum length.
- Instrumented flow test against a fake API: activation → setup → unlocked main screen.
  **Single device connected.**

## Non-goals
Daily unlock, grace, idle re-lock (Task 11). Step-up (Task 12).

## Depends on
Tasks 08 and 09.

## References
`data/repository/UserRepository.kt`, `store/user/UserSessionStore.kt`, `api/AuthInterceptor.kt`,
`MainActivity.kt` (NavHost start destination), `ui/screens/LoginScreen.kt`; the design doc.

## Notes from Task 09 (BE)

`auth/nonce` takes no body. `auth/secret` needs the session token **and** `{nonce,
nonceSignature}` in the body (see the contract in Task 09's Status); the first secret is accepted
only while the phone has none, a change needs `oldSecret`. `deviceFingerprint` for the other
endpoints is the one `devices/activation-requests` returned: keep it in the session record.

## Manual test guide (for the person testing on a device)

Some things only a real phone shows: the Keystore key, the PEM and signature formats the BE accepts,
and that the fingerprint matches on both sides. Test against the local BE.

**Device safety:** use one device and tell the agent which. The agent never runs `adb uninstall`. To
reset the app, run `adb shell pm clear com.zephyr.boreal` yourself (or Settings → Apps → Clear data).

### Setup (once)
- BE running locally: `php artisan serve --host=0.0.0.0`. Set `BASE_URL_DEV` in the app's
  `local.properties` to it (emulator: `http://10.0.2.2:8000/api/`; a real phone: your PC's LAN address;
  cleartext HTTP works in debug builds).
- `MAIL_MAILER=log` in the BE `.env`, so an emailed code lands in `storage/logs/laravel.log`.
- An app user with role `A` (optionally an email) and an `AM` user to approve, both in company `002` (or
  whatever the code is). The approver can be Integra, or the calls below with an `AM` token from
  `POST /api/users/login`.

### Approver calls (if Integra is not used)
- `GET /api/devices/activation-requests?status=pending`
- `POST /api/devices/activation-requests/{id}/approve` with `{"delivery":"display"}` (the code is
  returned once) or `{"delivery":"email"}`
- `POST /api/devices/activation-requests/{id}/deny`
- `GET /api/devices` (model, fingerprint, last unlock); `POST /api/devices/{id}/revoke`

### Scenarios

| # | Scenario | Do | Expect |
|---|---|---|---|
| 1 | Happy path | Fresh app → enter `user@002` → note the fingerprint → approve (display) → enter the code → choose PIN → set and confirm | The fingerprint on the phone equals the one in the pending list; the main screen opens; `GET /api/devices` shows the phone model and fingerprint |
| 2 | Pattern | Repeat, choosing a pattern | Fewer than 5 dots are refused; a dot cannot be visited twice; tapping the dots in order also works |
| 3 | Email delivery | Approve with `email` | The code is in `laravel.log`; the approve response has no code |
| 4 | Wrong code | Enter a wrong code 4 times, then the right one | "Attempts left" counts down; the right one still works |
| 5 | Attempts exhausted | Enter 5 wrong codes | A message, and the screen returns to the first step |
| 6 | Deny / new request | Deny the request; also use "new request" while waiting | A clear message; the old request is superseded; a new fingerprint is shown |
| 7 | Resume | Kill the app while waiting for the code, and again after activation but before the secret is set | The app reopens on the same step, not the first one |
| 8 | PIN mismatch | Confirm with a different PIN | The entry restarts with a message |
| 9 | Offline | Airplane mode at each step | A clear offline message, no crash, retry works once back online |
| 10 | Session works | After activation, look at the main screen | Tiles and data load (the token is valid) and the user's state is right |
| 11 | Not yet possible, by design | Try to start a round or a loading | Fails: step-up arrives in Task 12. **Do not end a round**: round end still logs out until Task 11 |
| 12 | Session end | After 24 h, or `POST /api/devices/{id}/revoke` | The main screen asks to activate again (Task 11 replaces this with unlock) |

Report anything that differs, with the step number.

## Status

✅ Done 2026-12-12 (App, plus one small BE fix). JVM suite green (607 tests), ktlint and detekt clean,
all 146 instrumented tests green on one emulator. Not yet tried against the real BE by hand: the
manual test guide above is for that.

### What exists
- `security/`: `DeviceKeyManager` (EC P-256 in the Keystore, StrongBox with a TEE fallback, plus the HMAC
  key), `KeyEncoding` (PEM, fingerprint, base64; its test uses a fingerprint taken from the BE),
  `LocalVerifier` (`HMAC(key, salt ‖ secret)`).
- `DeviceActivationRepository`: request → activate → set the first secret → start over. Failures are
  typed (`ActivationFailure`) from the BE's `reason`; the screens turn them into Hungarian messages.
- Screens: `ActivationScreen` (user code → fingerprint + code, resumable), `SecretSetupScreen`
  (PIN or pattern, set + confirm, a mismatch restarts), new `PatternLock` and `PinPad` components.
- Start gate: `AppEntryViewModel` opens `activation`, `secret_setup` or `main` from the stored record.
- The record (`UserSessionStore`): `deviceId` removed; activation state, request id, fingerprint, last
  user code, secret kind, local verifier and salt, last server confirmation. `clearSession()` ends only
  the token; `deactivate()` forgets the activation. The DataStore file is left out of Auto Backup.

### Decisions made while implementing (approved with the plan)
- **BE fix:** `devices/activate`, `auth/unlock` and `auth/refresh` now set the user's `last_active`.
  It was null after activation and the App's `lastActive` is not nullable, so activation could not be
  parsed. Found by comparing the response with the DTO.
- `devices/activate` wraps its answer in `{data: ...}` (the old login does not): `DataEnvelopeDto`.
- A new request makes a new key under the same Keystore alias, so the record keeps no alias.
- `failedLocalAttempts` and `pendingOfflineUnlocks` are not in the record yet: Task 11 adds them.
- PIN: 6 to 12 digits in the UI (the BE takes 6 to 32). Pattern: 5 to 9 dots, any dot once; a fast drag
  also catches the dots it jumps over.
- If the server already holds a secret this phone never stored (the app died between the two), the
  screen says so and offers a new activation, which replaces the device.
- **Interim, until Task 11:** the "session ended" card on the main screen, and the login entry in
  Settings, open the activation again (`activation?restart=true`). `LoginScreen` stays but nothing
  leads to it for an app user. Round end and Settings still call `logout()`.

### Not possible yet, by design
Starting a round or a loading (needs the step-up of Task 12), unlocking and refreshing a session
(Task 11). A session lasts 24 h, then the phone is activated again.

### Manual test, round 1 (findings in `10-manual-test-cases/round-01.md`)
The happy path works; FE and BE fingerprints are equal. Fixed afterwards:
- **Activation form** has the company dropdown and a 3-character user name, like the old login; the
  request carries `name@company`. It scrolls above the keyboard (`imePadding`).
- **Waiting step** shows the requested `name@company` large, so a typo can be found together with the
  approver; the fingerprint is split into its four groups and breaks lines only between groups.
- `BorealButton` text is centred (the wrapped "Új kérés indítása" was left-aligned).
- **Secret setup**: a "Vissza" button and the system back return from PIN/pattern entry to the choice
  (forgetting the first entry). The error card is below the pad/pattern, so they do not jump. After a
  successful activation or save the screen stays "busy" until it is left (the entry used to flash back).
- **BE**: `GET /api/devices` lists only users that have a phone (`whereHas('latestDevice')`); the
  `device` of an entry is never null. Mails (activation code, master key) use the shared
  `x-mail.layout` (new logo URL, light blue) and the formal "Ön" form.
- **Not changed, by design**: the user name matching case-insensitively (`wyA` finds `wya`) is the
  database collation, the same as the old login.
- **App version** on the device list is the one sent at activation. It is refreshed when Task 11
  sends it with unlock/refresh (see the note there).
