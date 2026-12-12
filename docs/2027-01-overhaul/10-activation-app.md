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
