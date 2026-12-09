# Task 01 · App: store-details freshness after loading (ZB-31)

**Repo:** App · **Closes:** ZB-31 · **Size:** S

## Goal
After a load, every screen that shows or computes stock from the loaded store works from the
post-load quantities, never from a cached pre-load snapshot.

## Business context
Reported in ZB-31: a driver loaded 10 + 5. After starting the round, one quantity was missing.
Back in loading the 10 was visible; they added 1 (expecting 11), yet selling showed 10. The
July investigation (`d:\zephyrcohu-aru\docs\round-reset-investigation.md`) found
the backend applying every load line correctly (2,517/2,517), so the defect is on the phone.

## Starting / resulting state
- **Start:**
  - `ItemsRepository.saveSelectedItems` calls `POST storage/load` and **discards the
    response**, which is a `StoreResource` with the fresh quantities.
  - `StoresRepository.getStoreDetails` serves Room-cached details for
    `DEFAULT_CACHE_TIMEOUT_MS` (5 min).
  - It is called **without** `forceRefresh` in `StartErrandViewModel` (≈ line 192),
    `SelectStoreViewModel` (≈ lines 138–139), `SelectItemsViewModel` and `MainViewModel`.

  So a round started within 5 min of a load sells from pre-load stock.
- **Result:** the load response is written through to the store-details cache, and every
  "start of a stock-relevant flow" fetch is forced fresh.

## Data requirements
- Map the `storage/load` response (`StoreResource`) to the same entity `StoreDetailsDao` stores,
  and upsert it, together with its cache metadata timestamp.
- No schema change. `store_details` is a **cache** (durability classes).

## Behavioral requirements
1. `saveSelectedItems` returns the updated store details and writes them to the cache before
   reporting success.
2. `StartErrandViewModel` and `SelectStoreViewModel` (both the primary and the selected store)
   call `getStoreDetails(…, forceRefresh = true)`. Both flows are online-only already.
3. Review the other `getStoreDetails` call sites (`SelectItemsViewModel`, `MainViewModel.
   ensureStoreSessionPopulated`). These run mid-round and may be offline, so they keep the cached
   read. Document why in a KDoc line.
4. **Confirm the diagnosis** before closing: query production `debug_logs` (via the
   `mariadb-mcp-server` if connected, or an export the user provides) for the reporter's
   `load_store` and `view_store`/`start_round` rows around the incident. Check that the quantities
   the phone received at round start predate the load. Record the finding in this file's
   `## Status`.

## API requirements
None (uses the existing `POST storage/load` response).

## UI/UX notes
None.

## Testing requirements
- Repository unit test: a successful load writes the returned details into `StoreDetailsDao`.
- ViewModel tests: StartErrand and SelectStore request a forced refresh.
- Regression scenario test: a cached snapshot older than the load, then a load, then a round
  start within 5 min → the sell snapshot equals the load response quantities.

## Non-goals
Server-side strictness (Tasks 03–05) and the loading UI changes (Tasks 06–07).

## Depends on
Nothing. Ship first.

## References
`data/repository/ItemsRepository.kt`, `StoresRepository.kt`, `BaseRepository.kt`
(`networkBoundResource`), `ui/screens/StartErrandViewModel.kt`, `SelectStoreViewModel.kt`;
BE `StorageController::load`; [design-stock-transactions.md](design-stock-transactions.md) §1.2.
