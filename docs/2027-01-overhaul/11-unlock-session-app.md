# Task 11 · App: unlock, sessions, and removing the password login (ZB-20)

**Repo:** App · **Closes:** part of ZB-20 · **Size:** L

## Goal
Daily use: the user unlocks with their PIN or pattern, and it feels the same online and
offline. The session renews itself. Revoked or locked devices are handled. The password login
and the round-end logout are gone.

## Business context
[design-auth-device-activation.md](design-auth-device-activation.md) §3.3–§3.4, §5. From the
review: "the offline unlock and the online unlock should feel the same … no screen is frozen
after the correct PIN is entered; better to have a loading indicator."

## Starting / resulting state
- **Start:**
  - `MainViewModel` gates on check-token and password expiry;
  - `AppLockedScreen`, `ChangePasswordScreen` and `LoginScreen` exist;
  - round end runs `ReceiptsStore.resetReceipts()` → `resetSelectedStoreCurrentState()` →
    `UserRepository.logout()` (RN-migration Task 08b), with the RN-migration Task 10 `isPendingResetAfterPrint` crash
    consumer.
- **Result:** the Unlock screen is the gate for an activated app, with the behavior below.
  - Removed: `LoginScreen`, `ChangePasswordScreen`, `AppLockedScreen`, and
    `UserRepository.login/changePassword/logout`.
  - The round end performs only the local resets. `isPendingResetAfterPrint` keeps only its
    local-reset half.
  - A "change PIN/pattern" entry appears in Settings.

## Behavioral requirements
- **Unlock** (cold start, or after **15 min in the background**):
  1. Verify the entry locally against the HMAC verifier. This is instant.
  2. On success, **navigate on immediately**.
  3. In the background, if online: `POST auth/unlock` → store the new token and
     `lastServerConfirmedAt`. If offline: append to `pendingOfflineUnlocks`, and flush them via
     `POST auth/unlock-events` once connectivity returns.
  4. Local unlock is permitted only if `now − lastServerConfirmedAt < 24 h`. Otherwise the
     screen says an internet connection is needed and does a server unlock (step 3 in the
     foreground, with a `LoadingIndicator`).
  5. 5 failed local entries disable the local verifier until a successful server unlock.
- **Single-flight token handling:** an OkHttp `Authenticator` and interceptor. On 401 (expired)
  it calls `POST auth/refresh` (signature only). Concurrent 401s share one refresh behind a
  `Mutex`. A request waiting on an in-flight refresh is covered by its screen's normal loading
  state, so the UI never freezes.
- **Server disagreements**, routed from the background unlock or any call:
  - `401` wrong secret (e.g. changed on another install) → Unlock with an "online unlock
    required" message;
  - `423` locked → the "Az eszköz zárolva, keresse az adminisztrátort" screen;
  - `403` revoked → wipe the session record and keys, then go to Activation **with a message**
    saying the device was disabled by an administrator and a new activation is needed;
  - `401` `invalid_signature` from `auth/refresh` (the key no longer matches, e.g. after a
    reinstall or restore) → a message that the device must be activated again, then Activation.
  - A plain `401` on an ordinary call is never shown as such: the App refreshes first, and only
    the refresh answer above reaches the user.
- **Change PIN/pattern** (Settings): old secret → new → confirm → `POST auth/secret` (online
  only) → new local verifier.
- **Round end:** remove the `logout()` call from `PrintEndErrandViewModel.exit()` and from
  `MainViewModel.consumePendingResetAfterPrint()`. Keep the local resets and flag handling.
- `MainViewModel` gating: not activated → Activation; activated but locked → Unlock; unlocked →
  the existing main-screen logic. Replace the password-expiry and check-token gating. `users/
  check-token` may stay as a user-refresh call if still useful; decide in the task.

## API requirements
`auth/unlock`, `auth/refresh`, `auth/unlock-events`, `auth/secret` (Task 09).

## Testing requirements
- Unit:
  - the grace-window boundaries (23:59 vs 24:00);
  - idle re-lock timing via a fake clock and lifecycle;
  - local attempt limit;
  - offline unlock queue and flush;
  - single-flight refresh (N concurrent 401s → 1 refresh call);
  - **the unlock path never awaits the network**: the ViewModel test uses a suspended fake API
    and asserts navigation happened;
  - error routing for 401/423/403;
  - the round-end exit no longer calls logout.
- Instrumented: unlock → main. A wrong PIN shows an error and the attempt count. **Single device
  connected.**

## Non-goals
Step-up (Task 12).

## Depends on
Task 10.

## References
`ui/screens/MainViewModel.kt`, `PrintEndErrandViewModel.kt`, `SettingsScreen.kt`,
`AppLockedScreen.kt`, `LoginScreen.kt`, `ChangePasswordScreen.kt`, `api/AuthInterceptor.kt`,
`store/user/UserSessionStore.kt`; `rn-migration-tasks/08b-print-end-errand.md`,
`10-startup-sync-and-refresh.md` (the behaviors being changed).

## Notes from Task 09 (BE)

`auth/unlock` and `auth/refresh` take `{deviceFingerprint, nonce, nonceSignature[, secret]}` and no
token. A session that ended (revoked, locked, expired) shows up as a plain 401 on any call; the
App then calls `auth/refresh`, whose `403 device_revoked` / `423 device_locked` / `401` answers
decide where to route. Offline unlocks go to `auth/unlock-events` (needs a valid token). All token
expiries are ISO-8601 UTC. See Task 09's Status for the full error table.

## Notes from Task 10 (App)

- The record already holds the secret kind, `localVerifier` and `verifierSalt` (made by `LocalVerifier`
  over `DeviceKeyManager.hmac`), `lastServerConfirmedAt` and the device fingerprint. Add
  `failedLocalAttempts` and `pendingOfflineUnlocks` here.
- Remove the interim route: `MainRoute` and `SettingsRoute` send `onNavigateToLogin` to
  `activation?restart=true`; unlock replaces that.
- `AuthInterceptor` ends only the token on a 401 (`clearSession()`); `deactivate()` forgets the
  activation (revoked device). The start gate is `startDestinationFor` in `AppEntryViewModel`: add the
  locked state there.
- The session expiry is ISO-8601 UTC and `StoredToken.isTokenExpired` parses it.

### From manual test round 1 of Task 10
- `appVersion` on `devices` is frozen at activation. Send `appVersion` (optional field) with
  `auth/unlock` and `auth/refresh`, and have the BE (`DeviceAuthService`, requests) update
  `devices.app_version`, so the device list shows the version actually in use.
