# ZB-21 / ZB-31 · Stock integrity: transactions, locking, ledger, idempotency

_Status: **design, draft 2** (review feedback incorporated). Covers every BE endpoint that
changes stock. Updated 2026-12-07._

## 1. Current state

### 1.1 Code
Stock lives in the `expiration_store` pivot (`expiration_id`, `store_id`, `quantity INT`,
timestamps), with no unique index on `(expiration_id, store_id)` and no CHECK constraint. **No
controller uses `DB::transaction` or row locks.**

| Endpoint | Writes | Problems |
|----------|--------|----------|
| `POST storage/lock_to_user` | `stores.user_id/state`, `users.state` | Check-then-set: two users can lock the same store. |
| `POST storage/load` | storage receipt + items, own-store pivot | Read-modify-write per line (lost update). No negative check. Client `startingQuantity`/`finalQuantity` stored unverified. A partial failure leaves a half-applied load. **Sets `stores.state='I'` at the end even though the store stays locked to the loader** (`user_id` is set until unlock), so Integra's `storage/update` and `rounds/start` see an "idle" store mid-load-session. Never touches the primary store. |
| `POST storage/unlock_from_user` | `stores`, `users` | Not atomic. A null `storeInUse` → 400. |
| `POST storage/update` (Integra) | pivot | Same read-modify-write. Toggles `state` L→I inside the request as a stand-in lock. Skips unknown lines silently. |
| `POST receipts`, `receipts/cancel` | receipts, items, VAT rows, pivot | Partial receipts on failure. Pivot `+=` on models loaded before the loop. |
| `POST rounds/start`, `rounds/finish` | rounds, round_receipts, stores, users | Multi-row state changes, not atomic. |

Every controller ends with `catch (Exception $e) { … throw new BadRequestException; }`. A new
domain exception has to be let through that filter, or it collapses into a bare 400.

### 1.2 Production data (`expiration_store` export, 2026-12-07)
- **2,738 rows, 0 duplicate `(expiration_id, store_id)` pairs.** The unique index can be
  added directly, with no dedupe step.
- **80 negative rows**:
  - **Store 1: 76 rows, −700 units in total.** 96 of its rows share one update minute
    (2026-08-24 17:13), which is the signature of an Integra `storage/update` batch. Store 1 is
    almost certainly a **primary** store (store types aren't in the export; confirm with
    `SELECT id, type FROM stores`). Integra books the primary side of each load, and loads were
    allowed to take more than the primary's count at load start, because the App has no upper
    bound. This is the "stock goes negative during loading" of ZB-21. The confirmed rule (§3.2)
    stops new negatives without requiring a cleanup of these rows.
  - **Store 4: 3 rows** (one batch, 2026-08-07 14:52) and **store 13: 1 row**. These are own
    stores. The likely cause is a load or sale computed against a stale App snapshot (ZB-31). A
    `debug_logs` lookup for those timestamps would confirm it.

## 2. Answers from review, and the patterns used

**Follow current Laravel practice; don't invent.** The building blocks are framework or database
standard (verified against the Laravel 13 docs):
- **`DB::transaction(fn, attempts: N)`** commits or rolls back automatically and **re-runs the
  closure on a concurrency error**. Laravel's `DetectsConcurrencyErrors` covers both deadlocks
  and lock-wait timeouts. Side effects that must not run on rollback (mail, jobs) use
  `afterCommit()`.
- **`lockForUpdate()`** inside the transaction, the documented pessimistic-locking pattern (the
  docs' own example is a balance transfer, which is our case exactly). Under InnoDB's default
  REPEATABLE READ, a locking read sees the latest *committed* row, which is what a balance check
  needs. The isolation level stays as it is.
- A **unique index** plus `insertOrIgnore`/`upsert` makes "create the pivot row if it is missing"
  race-free.
- An **action/service class** in `app/Services` (approved) owns the operation (the best-practices
  "extract focused business operations" rule). Controllers stay thin.

**"Will a good transaction pattern retire the store-state update queries?" Partly. There are
two kinds of `stores.state` writes:**

| Kind | Where | Fate |
|------|-------|------|
| **In-request stand-in locks**: set `L`, do work, set `I` in the same request | `storage/load` (L…I), `storage/update` (L…I) | **Retired.** A `lockForUpdate` on the store row inside the transaction does the job properly and can't leak. This also removes the bug where `load` sets `I` on a store that is still locked to its loader. |
| **Workflow states spanning requests**: locked for loading (`L`, from `lock_to_user` until `unlock_from_user`), on round (`R`, from `rounds/start` until `rounds/finish`) | lock/unlock, round start/finish | **Stay**, because a DB transaction can't span requests. They are business leases. They become **atomic**: a conditional update inside a transaction (`… WHERE id = ? AND state = 'I' AND user_id IS NULL`, 0 affected rows → the existing 507/400 response). |

**"Will retries prevent too many 4xx?" Yes.** With row locks, a concurrent request **waits**
(InnoDB lock wait) rather than fails. All stock writers lock rows in **one deterministic order**
(store row first, then pivot rows by `expiration_id`), which removes the usual deadlock cause.
The few remaining concurrency errors are absorbed by `attempts: 3`. At ~40 stores per company
with rare simultaneous writes on the *same* rows, contention-driven 4xx should effectively never
happen. **A 4xx then means only a business rule** (insufficient stock, wrong state), never
contention.

## 3. Design

### 3.1 `App\Services\StockService` (working name)
It is the single owner of `expiration_store` writes. Sketch:

```php
/** @param list<array{expirationId: int, change: int}> $lines */
public function apply(Store $store, array $lines, StockMovementReason $reason,
                      Model $source, NegativeStockPolicy $policy): StockApplyResult
```

It must run inside the caller's `DB::transaction(..., attempts: 3)`, because the caller also
writes its own records (storage receipt, receipts) atomically with the stock change.
1. `insertOrIgnore` the missing `(expiration_id, store_id)` rows with quantity 0.
2. Lock: `expiration_store` rows for the store, `whereIn('expiration_id', …)`,
   `orderBy('expiration_id')`, `lockForUpdate()`. The store row itself is locked first by the
   caller.
3. `new = current + change`. Under `RejectWorsening`, a line fails if
   `new < min(0, current)`: it may not go below zero, and a line already negative may not go
   lower. Collect **all** failures and throw one `InsufficientStockException` carrying
   `{expirationId, available, requested}` per line. The exception renders itself as a `409` JSON
   response (Laravel's renderable-exception convention). Under `AllowAndFlag`, apply anyway and
   flag the movement if `new < 0`.
4. Update the pivots and append `stock_movements` rows (§3.3).
5. Return the server-computed `starting`/`final` per line.

Enums `StockMovementReason` and `NegativeStockPolicy` are PHP backed enums. Their location
(`app/Enums`, the `make:enum` default) is approved (2026-12-08).

### 3.2 Loading (`storage/load`, ZB-21)

**The rule, as confirmed by Integra (2026-12-08):**
- The mechanism is unchanged. The load starts from a snapshot of the **primary** store and the
  **driver's store** (the store locked to the loader). The changes upload at the end, and
  **Integra keeps booking the primary side**. The BE never writes the primary during a load.
- **For every line the load touches** (net change `c` per expiration, positive = into the
  driver's store), with `own₀`/`prim₀` being the quantities at load start:
  - driver's store: `own₀ + c ≥ min(0, own₀)`
  - primary store: `prim₀ − c ≥ min(0, prim₀)`
- So a line may not go below zero in either store, and a line that was already negative at
  load start may not get worse. Untouched lines are not checked, so existing negative rows do no
  harm.
- The rule reduces to a simple per-line range:
  `c ∈ [ own₀ ≥ 0 ? −own₀ : 0 , prim₀ ≥ 0 ? prim₀ : 0 ]`.
- Several loaders working from the primary at the same time is accepted. Each checks against the
  same primary count, and the physical stock is the real limit.

**Enforcement, in two layers:**
1. **The App clamps** each line to the range above, using the load-start snapshot (§4). In
   normal use the user can't even enter an invalid quantity.
2. **The BE re-checks** the same rule as a backstop, inside the transaction:
   - Driver's store: the store is locked to this loader, so nothing else writes it during the
     load. Its current value *is* `own₀`. It runs through `StockService::apply` with
     `RejectWorsening`, after locking the store row.
   - Primary: a **read-only** check against the current primary value (the company's `type = 'P'`
     store; the task confirms there is exactly one per company). The BE doesn't write the
     primary during a load, so its current value equals `prim₀`, unless Integra pushed an update
     mid-load, in which case the newer value is the more truthful one. No lock is needed.
   - A request with the same `expirationId` twice is rejected by validation (`distinct`), so `c`
     is always one net value per line.
   - Any violation → the whole load is rejected (`409`), with per-line details **plus a fresh
     snapshot of both stores**. The App redraws with real numbers and a Hungarian message naming
     the articles. Under normal use this only happens with a stale App snapshot (the ZB-31 class
     of bug).
- **Server-computed quantities:** the storage receipt items get `starting_quantity` and
  `final_quantity` from the locked rows. The client's values are kept only in `DebugLog`, so a
  mismatch is visible evidence of a stale client.
- **Idempotency:** a nullable unique `storage_receipts.idempotency_key`. The App generates it when
  the user confirms on Review and persists it in `StorageSessionStore`, then resends it on retry.
  A replay returns the original result. This covers timeouts after a commit, and double taps.

### 3.3 Stock ledger (`stock_movements`; enables ZB-25, audits ZB-31)
An append-only **record** table:

`id, company_id, store_id, expiration_id, change, quantity_after, reason (load|integra_update|
sale|storno|opening_balance|correction), source_type, source_id, user_id?, round_id?,
is_negative_flagged, created_at`

with indexes `(store_id, created_at)` and `(round_id)`.

- It is written only by `StockService`, in the same transaction as the pivot, so it is always
  consistent.
- ZB-25, per store and day: **opening** = current − Σ today's changes; **moved today** =
  today's rows grouped by reason; **available now** = the pivot. A per-round view filters on
  `round_id`.
- **Backfill (off season, so generous):** one `opening_balance` movement per non-zero pivot row
  at deployment. Do it as an artisan command (the best-practices rule for backfills), run once.
- Retention: a scheduled cleanup like the existing `DeleteOldRounds`/`DeleteOldLogs`, with a
  horizon such as 13 months.

### 3.4 Other writers
- **`storage/update` (Integra):** a transaction that locks the store row and calls
  `StockService::apply` with reason `integra_update` and policy `AllowAndFlag` (Integra is the
  system of record for corrections). It refuses with `423` while the store is locked to a loader
  or on a round, as today, but now based on the workflow state, which is correct again after the
  fix in §2. Unknown lines are **returned** in the response instead of silently skipped.
- **`lock_to_user`, `unlock_from_user`, `rounds/start`, `rounds/finish`:** transactions plus
  conditional state updates (§2). The July double-submit test (`RoundControllerTest`) must keep
  passing.

### 3.5 Sales and storno: never reject a receipt
The review is right that the edge case is narrow. During a round the store is bound to that round
and nobody else can change it, so the phone's store state and the server's don't diverge,
**provided the phone started from a correct snapshot**. ZB-31 is exactly how it didn't: the
round started from a cached pre-load snapshot, which most likely produced the negative rows in
stores 4 and 13.

So:
- `receipts` and `receipts/cancel` run in **one transaction per request** (all receipts and their
  pivot changes together, so no more partial receipts) through `StockService` with
  **`AllowAndFlag`**. A receipt the phone created is never rejected (business rule).
- After the ZB-31 fix, a flagged sale movement **should never occur**. If one does, it is a bug
  signal (the movement is flagged and logged), not a normal path.
- That business rule also means **no `CHECK (quantity >= 0)`** on the pivot: it would turn such a
  bug into a rejected invoice. The ledger flag is the safety net instead.

## 4. App changes (ZB-21, ZB-31)
1. **ZB-31 (Phase 0):** `saveSelectedItems` returns the `StoreResource` and writes it into the
   `StoreDetailsDao` cache. `StartErrandViewModel` and `SelectStoreViewModel` call
   `getStoreDetails(…, forceRefresh = true)`. Regression test: a load followed by a round start
   within 5 min → the sell snapshot reflects the load.
2. **409 handling:** a Hungarian message listing the affected articles; refresh the snapshot from
   the response.
3. **Idempotency key**, generated at confirm and persisted in `StorageSessionStore`, then cleared
   at the summary.
4. **Range clamp** in `resolveQuantityChange`: clamp each line to
   `[own₀ ≥ 0 ? −own₀ : 0, prim₀ ≥ 0 ? prim₀ : 0]` (§3.2), using the load-start snapshot taken in
   `SelectStoreViewModel`. This adds the upper bound against the primary, so replace the KDoc that
   calls it intentionally absent. A negative starting line can then only move toward zero.
5. **Visibility rule:** show an article if any of its expirations had non-zero primary or
   own-store stock **at load start** (`SelectStoreViewModel`'s snapshot) **or now**. Hide it
   only when all expirations are zero by both measures.
6. **Tile UI:** an article tile with an expiration accordion, reusing the sell flow's
   `SelectItemsScreen` pattern and `QuantityStepper`. Zero-quantity expirations stay visible
   inside a visible article.

## 5. Migrations / one-offs
1. Add the unique index `(expiration_id, store_id)` (no duplicates exist in production).
2. Create `stock_movements`. Add `storage_receipts.idempotency_key` (nullable, unique).
3. Run the opening-balance backfill command. It covers negative rows too. The 80 existing
   negative rows **need no cleanup first**: the rule only applies to touched lines and never
   lets them get worse.

## 6. Testing
- **Pest feature tests** for each writer:
  - all-or-nothing rollback (a failure injected mid-request → no pivot, receipt or ledger
    changes);
  - the load rule's boundaries for both stores:
    - exactly zero allowed, −1 rejected;
    - an already-negative line may improve but not worsen;
    - an untouched negative line doesn't block the load;
    - duplicate `expirationId` → validation error;
  - violation → 409 with details and a snapshot of both stores;
  - server-computed starting/final quantities;
  - idempotent replay → one storage receipt, same response;
  - ledger rows with the correct reason and `quantity_after`;
  - sales below zero → applied and flagged, never rejected;
  - the domain exception escapes the controller catch-all;
  - store state stays `L` after a load until unlock (regression for the state bug);
  - conditional lock → second concurrent locker gets 507.
- **A real-concurrency test** (the test DB is MariaDB, so it is possible): a second DB
  connection holds `lockForUpdate` on the rows while the load runs. Assert that it serializes and
  that the final quantity equals the sum of both changes. Put it in an opt-in Pest group if it's
  slow.
- **App:**
  - ZB-31 cache write-through and force-refresh;
  - 409 mapping;
  - idempotency key surviving process death;
  - the visibility rule's truth table.

## 7. Tasks
Implemented by Tasks 01 and 03–07; the ledger feeds Task 19 (see `00-overview.md`). The task
files are authoritative where they refine this design.
