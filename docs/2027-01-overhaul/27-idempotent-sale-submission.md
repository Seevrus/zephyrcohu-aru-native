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
