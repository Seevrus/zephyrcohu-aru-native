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
