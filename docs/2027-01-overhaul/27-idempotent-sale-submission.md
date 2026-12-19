# Task 27 · BE + App: a sale is booked exactly once

**Repo:** BE + App · **Closes:** — (bug found during Task 05) · **Size:** M

## Goal
Resending a sale never books it twice, and a sale the server has booked is never lost to the phone.

## Business context
If `POST receipts` commits but the reply is lost, the user retries. The server matches company,
serial number and year code, and answers with an empty `data`. `ReceiptsRepository.createReceipt`
reads that as "serial number taken", bumps the number and **books the sale a second time**, with a
second stock decrement.

An empty `data` is still right when the number belongs to a *different* sale (e.g. a stale local
receipt list after a reinstall). Only an idempotency key tells the two apart; comparing contents
cannot, because a customer can buy the same things twice.

Counts are not meant to change after an unsuccessful send, for loading and selling alike.

## Starting / resulting state
- **Start:**
  - Receipts have no idempotency key. The request is rebuilt from the draft on every retry.
  - After a failed send, the Review screen offers retry only, but the item rows can still be
    removed and discounted, and Back cancels the sale.
  - The "sent with errors" state lives in the ViewModel only, so it is lost on process death.
- **Result:** one key per sale; a retry returns the booked receipt; a sale with an unknown outcome
  is frozen until the server has answered.

## Data requirements
- BE: `receipts.idempotency_key` (string 36, nullable, unique).
- App: the key and an "outcome unknown" mark are persisted with the draft sale (a **record**).

## Behavioral requirements
- **BE `create_receipts`:** under the store lock, a receipt of the sender with the same key is
  returned in `data`, with no insert and no stock change. A serial number match with another key
  is skipped as today (empty `data`).
- **App:**
  - The key (UUID) is created once per sale, and kept through retries and serial number bumps.
  - **Unknown outcome** (network error, timeout, 5xx): the sale is frozen. No removing, discounting,
    adding or cancelling; only retry. This survives a restart, which brings the user back to it.
  - While a sale is unconfirmed, the round cannot be ended.
  - A **definite rejection** (4xx) leaves the sale editable and cancellable.

## API requirements
Each receipt of `POST receipts` takes `idempotencyKey` (UUID, required). The response shape is
unchanged.

## Testing requirements
- BE: same key twice → one receipt, one stock change, the receipt returned both times; same serial
  with another key → empty `data`; two simultaneous submits (concurrency group).
- App: the key is reused on retry and after process death; no edits or cancel while the outcome is
  unknown; a definite rejection stays editable.

## Non-goals
Offline selling. `receipts/cancel` (a repeated cancel is already harmless, Task 05). Orders.

## Depends on
Task 05.

## References
BE `app/Http/Controllers/ReceiptController.php`; the `load` replay in `StorageController`.
App `data/repository/ReceiptsRepository.kt`, `ui/screens/ReviewItemsViewModel.kt`,
`ReviewItemsScreen.kt`, `store/receipts/ReceiptsStore.kt`.

## Status

✅ Done (BE + App).

**What was built**

BE (`d:\zephyrcohu-aru`):
- `receipts.idempotency_key` is a string(36), **NOT NULL**, unique. The migration adds it nullable, fills the
  existing receipts with `UUID()` (one value per row), then makes it NOT NULL and unique.
- `POST receipts` requires `data.*.idempotencyKey` (UUID). Under the store lock, a receipt of the sender with
  that key is returned in `data`: nothing inserted, no stock change, no invoice mail again, whatever serial
  number the repeat carries. A serial number taken by a sale with another key is skipped as before (empty `data`).
  The response shape is unchanged.

App:
- The draft sale (`DraftReceipt`) holds `idempotencyKey` and `isCreateOutcomeUnknown`. `ReceiptsStore.beginSubmission()`
  keeps the sale's key or creates a UUID, sets the mark and writes both to disk before it returns.
  `confirmSubmission()` ends the mark; `rejectSubmission()` ends it and drops the key, so a changed sale is a new one.
  While the mark is on, the store ignores `updateCurrentReceipt` and `upsertSelectedItem`.
- `ReceiptsRepository.createReceipt` returns `SaleResult` (`Created` / `Rejected` / `Unknown`). The key is on every
  attempt, also after a serial number bump.
- The Review screen of a frozen sale shows an amber notice and only "Újraküldés": no delete or discount buttons,
  Back does not open the cancel dialog. After a restart the Sell tile opens the Review screen instead of Select Partner.
  "Kör zárása" is blocked with a reason while a sale is unsettled.

**Decisions (not in the spec)**
- Only 401, 403, 404 and 422 count as a definite rejection. A **400** is "unknown": the endpoint turns every
  exception, also one after the commit, into 400 (same reasoning as the load flow). The spec said "4xx".
- Five empty answers in a row (the serial number is taken every time) are a rejection: with the key on the
  request, an empty `data` means nothing was booked.
- The sale is marked unknown from the moment it is sent, not when the failure arrives, so a process killed
  mid-send also comes back frozen. On success the order is: receipt saved locally, stock counts decremented,
  then the mark ends. A kill in between retries and the server answers with the same receipt.
- Names: `isCreateOutcomeUnknown` (a cancel is a separate request); the column is NOT NULL (chosen with the user).

**Not covered:** offline selling. An old app version sends no key and
now gets 422, so the BE and the App go out together.

**Added by the pre-merge review (2026-12-19)**
- Invoices and stornos share one sequence of serial numbers. `POST receipts` and `POST receipts/cancel` both leave
  out of `data` an entry whose number is taken by either kind; the App sends it again with the next number.
- An accepted order is dropped from the draft, so a resend after a restart does not order twice.

**Manual guide (real device, BE with the migration run)**
1. Sell something, Véglegesítés, and switch on flight mode right after the confirmation (or kill the network
   before the answer). The Review screen shows the amber notice and "Újraküldés" only; item rows have no
   "Törlés"/"Kedvezmények", Back does nothing, there is no "Elvetés".
2. Close the app (swipe it away), reopen, tap the Sell tile: the same Review screen is back. "Kör zárása" says a
   sale has no answer.
3. Network on, "Újraküldés": the sale goes through. In the BE there is exactly one receipt and the stock fell once.
4. A refused sale (e.g. a rejected request) stays editable: delete an item, Back asks to discard.

**Verification**
- BE: `ReceiptControllerTest` 35 (4 new: repeat with the same key, repeat with another serial, missing and invalid
  key), concurrency group 8 (1 new: a send of a sale another request is booking is answered with its receipt),
  full suite 393 passed, Pint clean. The new feature tests were seen failing first. The concurrency test was not
  run red: the lookup is inside the lock, so it only goes red if the lookup moves before it.
- App: ktlintCheck, detekt, the whole unit suite, `assembleDebug` and `compileDebugAndroidTestKotlin` green.
  New unit tests: `ReceiptsStoreTest` 7, `ReceiptsRepositoryTest` 12 (all 14 in the class pass),
  `ReviewItemsViewModelTest` 9, `MainViewModelTest` 1, `EndErrandViewModelTest` 1. Emulator only:
  `ReviewItemsScreenContentTest` 25 (3 new), 0 failures. The manual guide is NOT run on a device.
