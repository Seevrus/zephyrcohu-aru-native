# Task 04 · BE: strict, transactional loading endpoints (ZB-21)

**Repo:** BE · **Closes:** BE part of ZB-21 · **Size:** M

## Goal
`storage/lock_to_user`, `storage/load`, `storage/unlock_from_user` and Integra's
`storage/update` become atomic, use `StockService`, and enforce the confirmed loading rule.

## Business context
The loading rule was confirmed by Integra on 2026-12-08:
- A load starts from a snapshot of the **primary** store and the **driver's** store (the store
  locked to the loader). The changes upload at the end, and **Integra keeps booking the primary
  side**, so the BE never writes the primary during a load.
- For every line the load **touches**, neither store may end below zero relative to its
  load-start quantity, and a line that was already negative may not get worse. Untouched lines
  are not checked.
- Several loaders working from the primary at the same time is accepted; the physical stock is
  the real limit.

## Starting / resulting state
- **Start** (`StorageController`):
  - `load` does a non-atomic read-modify-write, has no negative check, and stores the client's
    `startingQuantity`/`finalQuantity` unverified.
  - `load` toggles `stores.state` `L`→`I` inside the request, leaving the store **`I` while it is
    still locked to the loader** (bug).
  - `lock_to_user` is check-then-set.
  - `load_from_integra` toggles `L`→`I` as a stand-in lock and silently skips unknown lines.
- **Result:** all four endpoints run in `DB::transaction(..., attempts: 3)`. In-request state
  toggles are gone, and the workflow states (`L` from lock until unlock) are set by conditional
  updates. Loads are strict, server-computed and idempotent.

## Data requirements
- Migration: `storage_receipts.idempotency_key` (string, nullable, unique).
- `LoadStoreRequest`:
  - add `data.idempotencyKey` (`required|uuid`);
  - add `distinct` on `data.changes.*.expirationId`;
  - keep `startingQuantity`/`finalQuantity` accepted. They are logged, not trusted.

## Behavioral requirements
- **`lock_to_user`:** inside a transaction, keep the existing refusal checks and responses (507
  ×2, 403, 422, 404). The lock itself is a conditional update
  (`UPDATE stores … WHERE id = ? AND state = 'I' AND user_id IS NULL`); 0 affected rows → `507`
  "Store is already locked."
- **`load`:**
  1. If `idempotency_key` already exists for this user → return that receipt's original
     response (no re-apply).
  2. Lock the user's `storeInUse` row. Reject with the existing `404`/`422` cases.
  3. Read the company's primary store (`type = 'P'`; assert exactly one) and its pivot
     quantities for the touched expirations. This is a plain read with no lock; the BE doesn't
     write the primary here.
  4. Primary rule per line: `prim − c ≥ min(0, prim)`.
  5. `StockService::apply(driverStore, lines, Load, storageReceipt, RejectWorsening)`. The
     driver's store's current value equals its load-start value, because it is locked to the
     loader.
  6. Merge the violations of steps 4 and 5 into **one** `409`. The response includes the fresh
     snapshot of **both** stores (the same shape as `GET /stores/{id}`), so the App can redraw.
  7. Create the storage receipt and its items, with `starting_quantity`/`final_quantity` taken
     from `StockService`'s result. The client values go to `DebugLog` only.
  8. **Do not touch `stores.state`.** It stays `L` until unlock.
- **`unlock_from_user`:** a transaction with a conditional update. If the user has no store in
  use → `404` with a message (today it throws → 400).
- **`storage/update` (Integra):**
  - inside a transaction, lock the store row, refuse with `423` when `state != 'I'` or
    `user_id` is set;
  - resolve the lines, then call `StockService::apply(…, IntegraUpdate, null, AllowAndFlag)`;
  - **return the unresolved lines** (`articleNumber`, `expiresAt`) in the response instead of
    skipping them silently.
- The controllers' `catch (Exception) → BadRequestException` filter must let
  `InsufficientStockException` through.
- `DebugLog` writes that must survive a rollback happen outside the transaction closure.

## API requirements
- `POST storage/load`: body adds `idempotencyKey`. Success response unchanged (`StoreResource`).
  New `409`:
  `{ message, lines: [{expirationId, store: "primary"|"driver", available, requested}],
  primaryStore: {…}, driverStore: {…} }`.
- `POST storage/update`: the response adds `unresolved: [...]`. (Integra contract change; the
  user coordinates its timing.)

## Testing requirements
Update or extend the Pest feature tests for `StorageController`:
- the rule boundaries for both stores, including the cases where an already-negative primary or
  driver line improves (OK) or worsens (409);
- a touched-vs-untouched negative line;
- 409 body shape with both snapshots;
- all-or-nothing on violation (no receipt, no pivot, no ledger);
- idempotent replay (same key → one storage receipt, same body; also concurrently via the
  `concurrency` group);
- `distinct` validation;
- state stays `L` after a load and becomes `I` only at unlock (regression);
- two concurrent `lock_to_user` calls on one store → one 200, one 507;
- Integra update: 423 while locked, unresolved lines returned, flagged negatives.

## Non-goals
Receipts and rounds (Task 05). The App's handling of the 409 and the idempotency key (Task 06).

## Depends on
Task 03.

## References
`app/Http/Controllers/StorageController.php`, `app/Http/Requests/LoadStoreRequest.php`,
`LoadAnyStoreRequest.php`; [design-stock-transactions.md](design-stock-transactions.md) §2, §3.2,
§3.4.

## Status

✅ Done (2026-12-10). 90 tests and the 3 `concurrency` tests pass, Pint is clean.

**Built (BE):**
- `StorageController`: all four endpoints write in one `DB::transaction(..., attempts: 3)` whose
  first statement locks the store row. No in-request state toggles remain.
- Migration `storage_receipts.idempotency_key`. `LoadStoreRequest` requires it and rejects a
  repeated `expirationId`.
- `InsufficientStockException::withSnapshot()` now merges its keys into the **top level** of the
  409 body (Task 03 had nested them under `snapshot`).
- `StoreFactory` states `primary()`, `secondary()`, `lockedBy($user)`; Pest helpers `actingUser()`
  and `holdLockInAnotherProcess()` (fixture `tests/Fixtures/hold_row_lock.php`).
- The Postman load request sends an `idempotencyKey`.

**Added beyond the requirements (approved with the plan):**
- `load` needs the store in state `L`, else `422` "Store is not locked for loading.".
- `unlock_from_user` does not free a store on a round (`R`); it answers `404` "User has no store
  in use.".

**For Task 06 (App):**
- Send `data.idempotencyKey` (UUID). Until then every load from the App fails validation.
- 409 body: `{ message: "Insufficient stock.", lines: [{expirationId, store: "primary"|"driver",
  available, requested}], primaryStore, driverStore }`. `requested` is the number of units that
  would have left that store. One expiration can appear once per store. The two stores are
  `StoreResource` objects without a `data` wrapper.
- A replayed key returns `200` with the **current** state of the store that was loaded, also after
  unlock. The success shape is unchanged.

**For Integra:** `POST storage/update` returns `{ data: {…store}, unresolved: [{articleNumber,
expiresAt}] }`.

A load needs exactly one primary store per company (none → `404`). `StoreController::create_stores`
used to allow only one across all companies; fixed separately.
