# Task 12 · App: step-up before round start and load start (ZB-20)

**Repo:** App · **Closes:** ZB-20 (with 08–11) · **Size:** S

## Goal
Starting a round and starting a load both ask for the PIN or pattern again, and the server
checks it.

## Business context
ZB-20: "Mivel ezek magántelefonok, elvárás, hogy fontosabb műveletek előtt (körindítás, rakodás
indítása) kérjük be a mintát." Both operations are online-only already. Design §3.5.

## Starting / resulting state
- **Start:** `StartErrandViewModel` calls `rounds/start`; `SelectStoreViewModel` calls
  `storage/lock_to_user`. Both now fail without `X-Step-Up` (Task 09).
- **Result:** a reusable `StepUpDialog`. Its grant is attached to exactly the one call it was
  requested for.

## Behavioral requirements
- On the forward action:
  1. Open `StepUpDialog`, which shows the PIN pad or `PatternLock` per `secretKind`.
  2. On entry, call `POST auth/step-up {purpose}`.
  3. With the returned grant, perform the operation with `X-Step-Up`.

  Steps 2 and 3 run as **one continuous action** behind a single `LoadingIndicator`.
- A wrong secret keeps the dialog open with an error. Lock/revoke route as in Task 11.
- The grant is held only in the ViewModel's UiState for that single call and never persisted. It
  expires server-side after 2 min.
- Cancelling the dialog leaves the screen unchanged.
- Purposes: `start_round` (StartErrand), `start_loading` (SelectStore lock).

## API requirements
`POST auth/step-up`; the `X-Step-Up` header on `rounds/start` and `storage/lock_to_user`.
Pass the header as an explicit Retrofit `@Header` parameter on those two calls (not via the
interceptor), so it can't leak onto other requests.

## UI/UX notes
Reuse Task 10's PIN pad and `PatternLock` in a `BorealAlert`-styled dialog. Title, e.g.
"Megerősítés szükséges".

## Testing requirements
- ViewModel: dialog → step-up → operation ordering; a wrong secret keeps the dialog; cancel is a
  no-op; the grant is not reused for a second attempt (each attempt requests a new one).
- Instrumented: start round with step-up against a fake API.

## Non-goals
Step-up for any other operation.

## Depends on
Task 11.

## References
`ui/screens/StartErrandViewModel.kt`, `SelectStoreViewModel.kt`, `api/*ApiService.kt`; the
design doc §3.5.

## Notes from Task 09 (BE)

`auth/step-up` takes the session token and `{nonce, nonceSignature, secret, purpose}` (a fresh
nonce from `auth/nonce` each time); the grant lasts 120 s and is used up by the first request that
shows it, even one that then fails validation. A missing or used grant is `403 step_up_required`.
A wrong secret counts towards the same lockout as unlock (`401 invalid_secret` + `attemptsLeft`,
`423 device_locked` at the 5th).

## Notes from Task 11

- `auth/step-up` shares the wrong-entry counter: besides `401 invalid_secret` (+ `attemptsLeft`,
  `retryAfter`) it can answer `429 retry_later` + `retryAfter`; show the wait.
- Route the call through the main `DeviceAuthApiService`: an expired token is renewed by
  `TokenAuthenticator`, and `423`/`403` device answers are handled by `AuthInterceptor`.

## Manual test guide

Needs a phone or emulator that is activated and unlocked, and a user who may both load and start a
round.

| # | Steps | Expected |
|---|-------|----------|
| 1 | Start errand: choose store and partner list, tap "Kör indítása" | "Megerősítés szükséges" opens with the PIN pad (or the pattern) and "Mégse" |
| 2 | Tap "Mégse" | The dialog closes; the choices are still there; no round was started |
| 3 | Again, enter a wrong PIN / pattern | The dialog stays and shows the attempts left |
| 4 | Keep entering wrong ones until the 5th | A countdown appears and the entry is disabled until it ends |
| 5 | After the wait enter the right one | One loading indicator in the dialog, then the round is started |
| 6 | Loading: choose a store, tap the forward arrow, enter the secret | The store is locked and the item screen opens |
| 7 | Switch the internet off, open the dialog on Start errand, enter the secret | The dialog stays with the "no internet" message |
| 8 | Lock the phone from the server side (or 20 wrong entries), then enter in the dialog | The dialog closes and the locked device screen appears; after the admin unlock and retry the app works |
| 9 | Repeat 1–5 with the other secret kind (change it in Settings) | Same behaviour |

## Status

Done (2026-12-14). App only; the BE already enforced the step-up.

- `auth/step-up` in `DeviceAuthApiService`; `X-Step-Up` is a `@Header` parameter of
  `RoundApiService.startRound` and `StoreApiService.selectStore`, so `RoundsRepository.startRound` and
  `StoresRepository.selectStore` take the grant.
- `SessionRepository.stepUp(secret, purpose)` returns `Granted(grant)` or `Refused(UnlockResult)`. It
  runs outside the session lock, because an expired token is renewed while it waits.
- `StepUpPrompt` (one per view model) holds the dialog's state and runs the operation;
  `ui/components/StepUpDialog` shows it. The dialog stays busy until the operation and the loading after
  it are done, so there is one loading indicator.
- Deviation: the grant is not kept in the UiState. It is only passed to the operation as an argument.
- A wrong step-up entry leaves the phone's own unlock check alone.
- A `403 step_up_required` on locking a store no longer reads as "belongs to another user".
- The `X-Step-Up` header is redacted in the request log.

Verified: unit tests, `ktlintFormat`, `detekt`, and the 146 instrumented tests on the emulator, including
`StepUpFlowTest` (unlock → round start → PIN → grant sent, against an in-memory server).
The manual test guide above passed (2026-12-14).
