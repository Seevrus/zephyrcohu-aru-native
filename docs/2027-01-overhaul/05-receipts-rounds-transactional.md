# Task 05 · BE: transactional receipts, storno and round lifecycle

**Repo:** BE · **Closes:** — (integrity groundwork for ZB-21/24/25) · **Size:** M

## Goal
Receipt creation, storno, round start and round finish become all-or-nothing, and every stock
change they make goes through `StockService`, landing in the ledger.

## Business context
- A failure halfway through `POST receipts` today leaves some receipts stored and some not, with
  stock already partly decremented.
- Round start and finish change rounds, stores and users without atomicity.
- **A receipt the phone created is never rejected on stock grounds.** It has already been handed
  to the customer. During a round, the store is bound to that round, so the phone and server stock
  shouldn't diverge. A sale below zero is therefore a bug signal (e.g. the ZB-31 stale snapshot):
  it is applied and **flagged**, never refused.

## Starting / resulting state
- **Start:** `ReceiptController::create_receipts` and `update_receipts` (cancel) update pivots via
  models loaded before the loop. `RoundController::start_round`/`finish_round` use check-then-set
  states.
- **Result:**
  - one `DB::transaction(..., attempts: 3)` per request;
  - the store row is locked first;
  - stock changes go through `StockService` (`Sale` / `Storno`, `AllowAndFlag`, `round_id`
    set);
  - round state transitions are conditional updates.

## Data requirements
None beyond Task 03.

## Behavioral requirements
- **`create_receipts`:**
  - in a transaction, lock the store in use, insert all receipts with their items, other items
    and VAT rows;
  - aggregate the item quantities per expiration, then call `StockService::apply` once with
    negative changes, `Sale`, `AllowAndFlag`, source = the receipt and `round_id` = the active
    round;
  - the existing "item/expiration not found" warnings (DebugLog) stay, outside the transaction.
- **`update_receipts` (storno):** the same pattern, with positive changes and reason `Storno`.
- **`start_round`:**
  - in a transaction, lock the store row;
  - the existing refusals and response codes stay;
  - set store and user state `R` with conditional updates
    (`WHERE id = ? AND state = 'I'`; 0 rows → the existing "Store is not idle" response).
- **`finish_round`:**
  - in a transaction, lock the round row;
  - the "already finished" check runs under the lock, which is the July double-submit guarantee
    (`RoundControllerTest` must keep passing);
  - create the round receipts, reset the store and user to `I`, set `round_finished`.
- Flagged movements also write a `DebugLog` row (`type: 'warning'`, model `stock_negative`)
  after commit, so they're visible alongside the existing instrumentation.

## API requirements
None (responses unchanged).

## Testing requirements
- Feature tests: a mid-request failure in a multi-receipt request (e.g. invalid data injected on
  the 2nd receipt via a test double) → no receipt and no stock change.
- A sale below zero → `201`, the movement flagged, a DebugLog warning.
- Storno restores stock, with a ledger reason of `Storno`.
- Round start/finish concurrency: two finishes → one succeeds, the other `422`, no duplicate
  round receipts (extend the existing test). Two starts on one store → one success.
- Ledger rows carry `round_id`.

## Non-goals
Any App change. Stock-list reporting (Task 19).

## Depends on
Task 03. Can run in parallel with Task 04.

## References
`app/Http/Controllers/ReceiptController.php`, `RoundController.php`,
`tests/Feature/RoundControllerTest.php`; [design-stock-transactions.md](design-stock-transactions.md)
§3.4–§3.5.

## Status

✅ Done 2026-12-10 (BE). 101 tests and 6 concurrency tests pass.

**Built:**
- `receipts`, `receipts/cancel`, `rounds/start`, `rounds/finish` each run in one
  `DB::transaction(..., attempts: 3)` whose first statement locks the store row.
- Receipt stock goes through `StockService` (`Sale` / `Storno`, `AllowAndFlag`, `round_id` = the
  sender's open round on the store). Without a store in use, receipts are stored with no stock
  change, as before.
- `StockService` writes the `DebugLog` warning itself (`type: 'warning'`, `model:
  'stock_negative'`, `detail: {reason, storeId, lines: [{expirationId, quantity}]}`) after commit.
  This covers every `AllowAndFlag` writer, so Integra updates too.

**Deviations:**
- `StockService::apply` is called **once per receipt**, not once per request, so that each ledger
  row names its receipt.
- `finish_round` locks the **store, then the round** (not only the round), to keep one lock order.

**Added beyond the requirements (approved with the plan):**
- Cancelling an already cancelled receipt returns it unchanged and adds no stock.
- `finish_round` resets the state of the round's driver, not of the sender (emergency close).
- `rounds/start` refuses a user who holds a store: `400` "User already has a store in use.".

**Open, see Task 27:** if `POST receipts` commits but the response is lost, the App's retry
gets an empty `data`, and `ReceiptsRepository.createReceipt` bumps the serial number and creates
the sale a second time.

**For Task 19:** `opening = current − Σ changes of the day` has to leave out `opening_balance`
rows.

**Deployment:** Tasks 03–05 are in, so the opening-balance SQL ([appendix-sql.md](appendix-sql.md))
can be run after the next deploy.
