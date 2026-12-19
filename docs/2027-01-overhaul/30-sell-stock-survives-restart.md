# Task 30 · App: the sell screen's stock survives an app restart

**Repo:** App · **Closes:** — (bug found during Task 19) · **Size:** S

## Goal
After the app is restarted during a round, the sell screen still shows what is really left.

## Business context
The stock the sell screen shows is not derived from the receipts. It is a separate copy of the
store:
- at round start the store is downloaded and cached in Room (`store_details`);
- the same quantities are held in memory by `StoreSessionStore`, and every sale and storno adjusts
  **only that in-memory copy**;
- after a restart the memory is empty, and `SelectItemsViewModel` / `MainViewModel` refill it from
  the cache.

So the cache can still hold the quantities of the round start. Example: the store starts with 10,
the driver sells 4, the app restarts offline, and the sell screen offers 10 again. The receipt is
not lost, only not subtracted.

It happens when the store cannot be downloaded again after the restart: the phone is offline, or
the last download is under 5 minutes old. The wrong quantities then stay in memory after the
connection returns. The server accepts the oversale (`NegativeStockPolicy::AllowAndFlag`) and only
flags the negative stock.

Related: a storno made while `StoreSessionStore` is still empty after a restart adjusts nothing
(`ReceiptDetailsViewModel.restoreCanceledQuantities` returns early).

Found by reading the code, not yet reproduced.

## Starting / resulting state
- **Start:** `StoreSessionStore` is in memory only.
- **Result:** its state is saved on the phone after every change and restored after a restart, as
  `StorageSessionStore` does for a loading.

## Data requirements
The round's store state (the state at round start and the current one), in DataStore. It is a
**record** of the running round: a destructive cache migration must not drop it.

## Behavioral requirements
- After a restart during a round, the saved state is used. The cached or downloaded store is only
  the fallback when nothing was saved.
- The restore is complete before the first screen reads or changes the state, so a sale or storno
  right after the start is not lost or overwritten.
- A new round start replaces the saved state; the end of the round clears or resets it, as the
  in-memory state is handled today.
- A saved state that belongs to another store or cannot be decoded is ignored.

## Not a solution
Subtracting the local receipts from the reloaded cache: a later download already contains some of
those sales, so they would be counted twice.

## API requirements
None.

## Testing requirements
- Unit: sell, recreate the store object, the quantities are still reduced; the same for a storno;
  round start replaces and round end resets the saved state; an unreadable saved state falls back
  to the download.
- Manual: the example above, on the emulator in airplane mode.

## Non-goals
Keeping the stock list (Task 19) on this state: it works from the server snapshot and the
receipts. Stopping the server from accepting an oversale.

## Depends on
—

## References
`store/store/StoreSessionStore.kt`, `StorageSessionStore.kt`; `ui/screens/SelectItemsViewModel.kt`,
`MainViewModel.kt`, `ReviewItemsViewModel.kt`, `ReceiptDetailsViewModel.kt`.

## Status

✅ Done (2026-12-17), App only.

### What was built
- `StoreSessionStore` now takes the DataStore and the application scope. Its two states (round
  start, current) are saved after **every** change (`setStore`, `sellItems`,
  `updateExpirationQuantity`, the reset, `clearStore`) under `draft_store_session_state`, and
  restored on creation (`DraftStoreSessionState`).
  - The writes are **not debounced** (unlike the other stores): a change is made once per sale or
    storno, and a debounce would lose the last one if the process dies right after.
  - The restore only fills an empty state, so a store set meanwhile (a round start) is never
    overwritten, and a write waits for the restore, so it cannot replace what is about to be read.
    An unreadable saved state counts as none.
  - `awaitRestored()` lets readers wait for the restore.
- Readers wait for it: `MainViewModel` (refill of an empty store), `SelectItemsViewModel`,
  `ReviewItemsViewModel` (before a sale is built), `ReceiptDetailsViewModel` (before a storno).
- The two refills (`MainViewModel`, `SelectItemsViewModel`) now also replace a saved state that
  belongs to **another store** than the round's, not only an empty one.

### Changed by the pre-merge review (2026-12-19)
Only the current stock is kept. Leaving a closed round clears it (it was set back to the round start), so a later
round of the same store always loads its stock anew. The reset sequence is `store/RoundReset`.

### Consequence, not worked around
The store is not downloaded again after a restart while a saved state exists, so an Integra
correction made during a round shows up only at the next round. Before, a restart while online with
a cache older than 5 minutes refetched it. A refetch would have to avoid counting the round's
sales twice, which is the problem this task removes.

### Manual test guide
Preparation: backend running, the App installed, a round running on a store with, say, 10 of an
article.
1. Sell 4 of it. Force-stop the App (recents → swipe away), turn airplane mode on, open the App.
   The sell screen offers 6, not 10.
2. Storno that receipt in the receipt details (online): 10 again. Force-stop and reopen offline:
   still 10.
3. Sell 2 more, force-stop **right after** the confirmation: after reopening it offers 8 (the last
   sale is not lost).
4. Airplane mode off: a sale of the remaining quantity goes through; selling more than 8 is not
   offered.
5. Finish the round, print, start a new round on another store: the sell screen shows that store's
   stock, not the old one.

### Verification
- 765 unit tests, `ktlintCheck`, `detekt` clean. New: `StoreSessionStoreTest` (8 cases) and the
  waiting and wrong-store cases in the Main, SelectItems, ReviewItems and ReceiptDetails tests.
- Instrumented, emulator only: the select-items, review-items, receipt-details, main and summary
  screen tests, 54 of 54.
- The restart itself (steps 1 to 5) is only covered by the unit tests above; it has not been run on
  a device yet.
