# Task 06 · App: strict loading logic (ZB-21)

**Repo:** App · **Closes:** App logic part of ZB-21 · **Size:** M

## Goal
The loading flow cannot produce a change that the confirmed rule forbids, survives retries
without double-applying, handles the server's `409` gracefully, and shows only the relevant
articles.

## Business context
The confirmed rule (Integra, 2026-12-08), for every line touched in a load, with
`own₀`/`prim₀` = the quantities **at load start**:
- driver's store: `own₀ + c ≥ min(0, own₀)`
- primary store: `prim₀ − c ≥ min(0, prim₀)`

This reduces to a range per expiration line:
`c ∈ [ own₀ ≥ 0 ? −own₀ : 0 , prim₀ ≥ 0 ? prim₀ : 0 ]`.

Visibility: an article appears only if, in the primary **or** the driver's store, it had a
non-zero quantity **at load start or now**. It disappears only when all its expirations are zero
by both measures.

## Starting / resulting state
- **Start** (Task 07 of the RN migration):
  - `resolveQuantityChange` enforces only a lower bound against the selected store. Its KDoc says
    there is deliberately no upper bound against the primary.
  - `StorageListItem` rows are built from the primary and selected-store snapshots persisted in
    `StorageSessionStore`.
  - `ItemsRepository.saveSelectedItems` posts the changes.
- **Result:** the range clamp, an idempotency key, 409 handling and the visibility rule are all in
  place. The flat-list UI is unchanged (Task 07 reshapes it).

## Data requirements
- `StorageSessionStore` (a **record**, DataStore) gains `idempotencyKey: String?`. It is
  generated (UUID) when the user confirms on `ReviewStorageChangesScreen`, reused on every retry
  of that submission, and cleared when Summary is reached or the session is abandoned.
- The load-start snapshot already exists: the initial primary and selected-store details taken
  in `SelectStoreViewModel`, refreshed by Task 01. Its quantities are `own₀`/`prim₀`. They must
  never be overwritten during the session, except by a 409 response (below).

## Behavioral requirements
1. **Range clamp:** `resolveQuantityChange` takes `own₀` and `prim₀` and clamps to the range
   above. Replace the KDoc with the confirmed rule, citing ZB-21. Typing beyond the bound clamps
   to the bound, as the current lower bound does.
2. **Visibility rule:** a pure function over (load-start snapshot, current edited state) →
   visible article IDs. Zero-quantity expirations of a visible article stay visible.
3. **Submit:** send `idempotencyKey` with `POST storage/load`.
   - On a network failure or timeout the user can retry; the same key is sent, so a load the
     server already committed is not applied twice.
   - After process death mid-submit, the persisted key is reused.
4. **409:**
   - Show a Hungarian `ErrorCard` listing the affected articles (name, expiration, which store,
     available vs requested).
   - **Replace the load-start snapshot** with the snapshots in the response, re-clamp the pending
     changes, and return the user to item selection with the changes kept.
   - The idempotency key is regenerated, because the submission changed.
5. **Unknown outcome** (network error, timeout, 5xx): the counts are frozen; only retry. Today
   Back leads to item selection, where they can be changed, and the reused key would then drop the
   change. This survives a restart.
6. Other errors are unchanged.

## API requirements
`POST storage/load` body adds `idempotencyKey` (UUID). `409` body shape is defined in Task 04.
Add the DTOs under `api/dto` and map them to domain errors in `data/mapper`.

## UI/UX notes
Strings in `strings.xml`, for example "A rakodás nem menthető, mert az alábbi tételek negatívba
mennének:". Reuse `ErrorCard`.

## Testing requirements
- Unit: a truth table for `resolveQuantityChange` (`own₀`/`prim₀` positive, zero, negative ×
  input below, within and above the range). A truth table for the visibility function.
- ViewModel:
  - the key is generated at confirm, reused on retry, and cleared at Summary;
  - counts cannot be changed after a send with an unknown outcome;
  - the key survives a re-created `StorageSessionStore` (process death);
  - a 409 replaces the snapshot, re-clamps the changes, and regenerates the key.
- Mapper test for the 409 DTO.

## Non-goals
The tile UI (Task 07). The step-up before load start (Task 12).

## Depends on
Tasks 01 and 04.

## References
`ui/screens/SelectItemsFromStoreViewModel.kt` (`resolveQuantityChange`),
`ReviewStorageChangesViewModel.kt`, `store/…/StorageSessionStore`,
`data/repository/ItemsRepository.kt`; [design-stock-transactions.md](design-stock-transactions.md)
§3.2, §4.

## Status

✅ Done (2026-12-11). 526 unit tests, `ktlintCheck` and `detekt` pass; the instrumented tests compile
but were not run. Tried on a device by the user, with the BE fix `b272203` (`storage/lock_to_user` had
lost `company` in Task 04).

**Built**
- `domain/utils/LoadRules.kt`: `loadChangeRange(own, primary)` and `visibleStorageItems(items)`.
  `resolveQuantityChange` now takes both quantities.
- `ItemsRepository.saveSelectedItems` returns `LoadResult`: `Saved`, `Conflict`, `Rejected` or
  `Unknown`. The 409 DTO is `LoadConflictResponseDto`.
- `StorageSessionStore`: `idempotencyKey` and `conflicts`, with `beginSubmission()` (written to disk
  before the send), `rejectSubmission()` and `applyConflict()`. A present key means "frozen":
  `updateQuantityChange` does nothing.
- While frozen the Loading tile opens Review, and Back there goes home. Back is ignored while sending.
- The conflict card is the first item of the item selection list, until the next send.

**Deviation (approved with the plan):** 400, 401 and 403 also count as an unknown outcome, not only
network errors, timeouts and 5xx. `StorageController::load` turns unexpected errors into 400, even
after the commit. Only 404, 409 and 422 unfreeze, because the server answers them only when it has no
load under the key. A load stuck as unknown is freed by unlocking the store on the server.

**For Task 07:** build the tiles from `displayItems`, which already applies the visibility rule, and
keep the conflict card.
