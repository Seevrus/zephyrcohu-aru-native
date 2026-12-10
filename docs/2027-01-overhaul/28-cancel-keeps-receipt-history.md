# Task 28 · App: cancelling a sale keeps the round's receipts

**Repo:** App · **Closes:** — (bug flagged in RN migration Tasks 01b and 01c) · **Size:** S

## Goal
Abandoning a sale clears only that sale's draft.

## Business context
`ReceiptsStore.resetReceipts()` also deletes every locally stored receipt (`DELETE FROM receipts`).
It runs when a sale is cancelled mid-round, so afterwards:
- the end-of-round list, totals and `rounds/finish` miss the earlier sales;
- serial numbers start over from the store's first one. The server skips the used numbers, and
  after `MAX_SERIAL_NUMBER_RETRIES` (5) the App cannot sell at all.

The server's receipts and stock are unaffected. Found by reading the code, not yet reproduced.

## Starting / resulting state
- **Start:** three mid-round paths call `resetReceipts()`:
  - `ReviewItemsViewModel.cancelReceipt`;
  - `ReviewItemsViewModel.removeItem`, when the last item is removed;
  - the exit warning of `SelectItemsScreen` (`SelectItemsViewModel.resetReceipts`).
- **Result:** they call `resetSellFlowDraft()`, which already exists.

## Behavioral requirements
- Only the draft sale (receipt, order, selections) is cleared on those paths.
- `resetReceipts()` stays for the places that end or start a round (`StartErrandViewModel`,
  `PrintEndErrandViewModel`, the pending reset in `MainViewModel`).

## Testing requirements
For each of the three paths: a stored receipt survives, the draft is gone, and the next serial
number follows the stored receipt. Reproduce first with a failing test.

## Non-goals
Freezing a sale with an unknown outcome (Task 27).

## Depends on
—

## References
`store/receipts/ReceiptsStore.kt`, `ui/screens/ReviewItemsViewModel.kt`,
`SelectItemsViewModel.kt`, `SelectItemsScreen.kt`.

## Status
✅ Done (2026-12-10).

- Reproduced first: `AbandonSaleKeepsReceiptsTest` drives the three paths against a real
  `ReceiptsStore` with an in-memory `ReceiptDao`; all three failed because the stored receipt was
  deleted.
- Fixed as specified. `SelectItemsViewModel.resetReceipts()` is now `resetSellFlowDraft()`.
- `FakeDataStore` moved from `ReceiptsStoreTest` to its own test file.
- `testDebugUnitTest` (515 tests), `ktlintCheck` and `detekt` pass. Not tried on a device.
- Receipts already lost on a phone stay lost locally; the server's copies are unaffected.
