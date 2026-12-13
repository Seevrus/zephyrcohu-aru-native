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

## Decided while planning (2026-12-13)

- **Wrong entries: timeouts, then lock** (replaces "5 failures lock the phone"). After the 5th wrong entry in
  a row wait 30 s, after the 6th 1 min, the 7th 5 min, from the 8th 15 min; the 20th locks the phone until an
  admin unlocks it. Ordinary unlocks are checked on the phone only, so there the 20th wrong entry turns the
  offline check off (the next unlock needs the server, not an admin).
- **Offline grace stays 24 h.**
- **A role change (add or remove) ends the phone's token**; the App renews it silently.
- `AppLockedScreen` **stays**: it is the "user has no app role" screen, not a password or device lock.
- Unlock is a navigation destination driven app-wide; a "forgotten PIN/pattern" link starts a new activation.

## Manual test guide (for the person testing on a device)

Setup, device safety and approver calls are the same as in Task 10's guide. Run the BE migration first
(`php artisan migrate`). The phone needs an activated user with role `A`. Extra admin calls:
`POST /api/devices/{id}/revoke`, `POST /api/devices/{id}/unlock`, `POST /api/users/roles` and
`POST /api/users/roles/delete`.

| # | Scenario | Do | Expect |
|---|---|---|---|
| 1 | Unlock online | Kill the app, open it, enter the PIN/pattern | The main screen appears at once; `GET /api/devices` shows a new "last unlock" |
| 2 | Unlock offline | Airplane mode, kill, open, unlock; then go online | Unlocks at once; after reconnecting the unlock appears in the BE (`device_auth_events`, `unlock_offline`) |
| 3 | Grace over | Offline, with the last server confirmation older than 24 h (e.g. move the phone clock forward a day, or back) | The screen says an internet connection is needed; online it unlocks with a short spinner |
| 4 | Wrong entries | Enter a wrong PIN 5, 6, 7, 8 times | Waits of 30 s, 1 min, 5 min, 15 min with a countdown; the countdown survives killing the app |
| 5 | Re-lock | Leave the app in the background for under, then over 15 minutes (middle of a sale) | Under: no lock. Over: unlock screen; after unlocking the same screen with the same data |
| 6 | Forgotten PIN | Tap "Elfelejtette a PIN-kódot?" | A dialog explains it is a new activation; "Mégse" changes nothing; disabled offline |
| 7 | Revoke | `POST /api/devices/{id}/revoke`, then use or unlock the app | A message that the phone was disabled, then the activation screen |
| 8 | Lock and admin unlock | Settings → change PIN, enter a wrong old PIN until the 20th (waits in between) | "Device locked" screen; after the admin unlock, "retry" leads back to unlock |
| 9 | Role removal | Remove role `A` with `POST /api/users/roles/delete`, then use or unlock the app | The "app locked" screen; adding the role back restores the app |
| 10 | Change PIN/pattern | Settings (online): old → new → confirm | The new one unlocks, the old one does not; a wrong old one is refused with attempts left |
| 11 | Round end | Finish a round and print | The app stays unlocked on the main screen, no activation or login prompt |
| 12 | App version | Install a build with a higher version and unlock | `GET /api/devices` shows the new version |
| 13 | Session renewal | Delete the phone's token in the DB (or wait 24 h) while the app is open, then open a list | The data loads after a normal spinner; nothing is asked |

Report anything that differs, with the step number.

## Status

✅ Done 2026-12-13 (App, plus BE changes).

### What exists
- `security/`: `AppLock` (locked at every start; re-locks after 15 min in the background), `UnlockPolicy`
  (24 h offline window, the wait schedule), `TimeSource`, `LocalVerifier.matches`.
- `data/repository/`: `SessionRepository` (unlock, single-flight refresh, offline unlock queue) and
  `DeviceStanding` (locked / deactivated). `api/TokenAuthenticator` renews an expired session; refresh and
  unlock use their own HTTP client, so a refresh can never wait for itself.
- Screens: `UnlockScreen` (also the "device locked" state and the forgotten PIN/pattern link), change
  PIN/pattern in Settings (reuses `SecretSetupScreen`).
- `AppEntryViewModel` publishes an `AppGate`; `MainActivity` follows it. Unlock is pushed on top of the
  open screen and popped on success, so a half-done sale survives a re-lock.
- Removed: login and password screens, `UserRepository.login/logout/changePassword`, the password-expiry
  handling, the login/logout tiles. Round end only does the local resets and drops the cached user stamp.
- **BE:** `devices.next_attempt_at` (**needs `php artisan migrate`**), `429 retry_later`, lock at 20,
  role changes end phone tokens, `appVersion` on unlock/refresh, unlock events accept 5 min of clock skew.

### Decisions made while implementing
- A server that rejects the phone's signature is asked once more with a new nonce before the activation
  is dropped, so a lost nonce cannot wipe a phone.
- A server unlock that refuses a PIN the phone accepted locks the app and requires a server unlock.
- A forgotten PIN/pattern cannot be reset offline (the link is disabled): a new activation needs the server.
- `users/check-token` stays as the user-data refresh.
- Requests and responses are logged in full, with the PIN or pattern, tokens, step-up grants and the
  activation code masked (`api/RedactingLogging`).
- Also removed as dead: `UserSessionStore.clearSession/updateSession`, `StoredToken.isTokenExpired`, and the
  "logged out" state of the main and rounds screens (an activated phone without a session shows the unlock).

### From manual test round 1 (`11-manual-test-cases/round-01.md`), fixed 2026-12-13
- An accepted entry keeps the unlock screen busy until it is left, so the pad no longer flashes up.
- A user without the app role on the phone is checked by the server before the app opens (when online), so
  the "no access" card no longer flashes after the role is given back.
- The unlock prompt shows the user code without the company code.
- Offline and "internet needed" cards are last on the screen, so nothing tapped moves when the network changes.
- Less space between the two error cards; margins on the "no access" card.
- A pattern shorter than 5 dots is cleared with a hint and not counted as a try.
- A pattern can only be drawn, both when setting and unlocking: tapping dots does nothing, and the separate
  screen-reader dot buttons are gone (the PIN is the alternative). Lifting the finger confirms, so the pattern
  setup has no "next" or "clear" button.
