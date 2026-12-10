# Task 03 · BE: stock foundation (unique pivot, ledger, `StockService`)

**Repo:** BE · **Closes:** part of ZB-21 · **Size:** M

## Goal
Introduce the single, transactional owner of all stock writes, plus an append-only stock
movement ledger. Later tasks move the endpoints onto it.

## Business context
No backend code uses transactions or row locks today. Every stock writer does read-modify-write on
`expiration_store`, which loses updates under concurrency and leaves partial writes on failure.
ZB-25 (stock list) needs the day's movements per store, which aren't recorded anywhere. The full
rationale is in [design-stock-transactions.md](design-stock-transactions.md) §1–§3.

## Starting / resulting state
- **Start:** `expiration_store(id, expiration_id, store_id, quantity, timestamps)` with no unique
  index. There is an `ExpirationStore` model, no service layer, and no `app/Enums`.
- **Result:**
  - a unique index on the pivot;
  - a `stock_movements` table and model;
  - `App\Services\StockService`, the `StockMovementReason` and `NegativeStockPolicy` enums in
    `app/Enums`, and `InsufficientStockException`;
  - opening-balance SQL and a retention cleanup.

  No endpoint uses the service yet (Tasks 04–05).

## Data requirements
- Migration: unique index `(expiration_id, store_id)` on `expiration_store`. Production has 0
  duplicates (checked 2026-12-07), so no dedupe step is needed.
- Migration and model for `stock_movements`, a **record** table, append-only:
  `id, company_id, store_id, expiration_id, change (int), quantity_after (int), reason,
  source_type, source_id (nullable morph), user_id?, round_id?, is_negative_flagged (bool),
  created_at`, indexed `(store_id, created_at)` and `(round_id)`.
- Enums (approved folder `app/Enums`, created with `php artisan make:enum`):
  - `StockMovementReason`: `Load`, `IntegraUpdate`, `Sale`, `Storno`, `OpeningBalance`;
  - `NegativeStockPolicy`: `RejectWorsening`, `AllowAndFlag`.

## Behavioral requirements
- `StockService::apply(Store $store, array $lines, StockMovementReason $reason, ?Model $source,
  NegativeStockPolicy $policy, ?Round $round = null): StockApplyResult`. Requirements:
  - **Must be called inside the caller's `DB::transaction(..., attempts: 3)`.** Guard with
    `DB::transactionLevel() > 0` and throw a `LogicException` otherwise.
  - Aggregate the lines per `expirationId`.
  - `insertOrIgnore` the missing pivot rows with quantity 0.
  - Lock the pivot rows `orderBy('expiration_id')->lockForUpdate()`. This deterministic lock
    order is a convention for **all** callers: lock the store row first, then the pivots by
    `expiration_id`.
  - `new = current + change`. Under `RejectWorsening`, a line fails if `new < min(0, current)`.
    Collect all failures, then throw `InsufficientStockException` with
    `{expirationId, available, requested}` per line. Under `AllowAndFlag`, apply anyway and set
    `is_negative_flagged` when `new < 0`.
  - Update the pivots, insert a ledger row per line, and return per-line
    `{expirationId, starting, change, final}`.
- `InsufficientStockException` renders itself (Laravel renderable exception) as a `409` JSON
  body: `{ message, lines: [...] }`. The caller can attach a snapshot (Task 04).
- Opening balances: one-off SQL in [appendix-sql.md](appendix-sql.md), no application code. It
  inserts one `opening_balance` movement per non-zero pivot row (including negatives) that has no
  movement yet.
- Retention: a `stock:prune-movements` command deleting movements older than 13 months,
  scheduled daily in `Kernel::schedule` next to the existing cleanups.

## API requirements
None in this task.

## Testing requirements
Pest feature/unit tests against the MariaDB test DB:
- `apply` outside a transaction throws.
- Missing pivot rows get created.
- `RejectWorsening` boundaries:
  - `0 → 0` is OK;
  - `5 − 5` is OK;
  - `5 − 6` fails;
  - `−3 + 1` is OK;
  - `−3 − 1` fails;
  - an untouched negative row is irrelevant.
- Multiple failures are reported together.
- `AllowAndFlag` flags `new < 0`.
- Ledger rows carry the correct `quantity_after`, reason and source.
- A rollback by the caller leaves no pivot or ledger change.
- Concurrency (opt-in group `concurrency`): a second DB connection holds `lockForUpdate` on a
  pivot row while `apply` runs on the first. Assert the final quantity equals the sum of both
  changes.

## Non-goals
Changing any controller (Tasks 04–05). No CHECK constraint (receipts must never be rejected;
see the design doc §3.5).

## Depends on
Nothing. Precedes 04, 05, 19.

## References
[design-stock-transactions.md](design-stock-transactions.md) §2–§3, §5; the Laravel 13 docs
"Database Transactions" (deadlock `attempts`) and "Pessimistic Locking" (`search-docs`); the
`laravel-best-practices` skill (architecture, migrations).

## Status

✅ Done (2026-12-10). 54 tests pass, the `concurrency` group passes, Pint is clean.

**Built (BE):**
- Migrations: unique `(expiration_id, store_id)` on `expiration_store`; `stock_movements`. Only
  `company_id` has a foreign key, so the history survives pruned rounds and deleted items/stores.
- `App\Enums\StockMovementReason` (`load, integra_update, sale, storno, opening_balance`) and `App\Enums\NegativeStockPolicy` (`reject_worsening, allow_and_flag`).
- `App\Models\StockMovement` (no `updated_at`).
- `App\Services\StockService::apply(...)` with the signature above. `StockApplyResult->lines` is
  `list<{expirationId, starting, change, final}>`, ordered by `expirationId`. `user_id` comes from
  `Auth::id()`. Every netted line gets a ledger row, a zero change included. An unknown expiration
  id throws `InvalidArgumentException`.
- `App\Exceptions\InsufficientStockException`: `->lines` is
  `list<{expirationId, available, requested}>` (`requested` = units to be removed),
  `->withSnapshot(array)`, renders 409 `{message: "Insufficient stock.", lines, snapshot?}`, not
  reported.
- `stock:prune-movements` (13 months, scheduled daily).
- Opening balances are plain SQL, not a command (decided 2026-12-10: it only ever runs once per
  database): [appendix-sql.md](appendix-sql.md).
- Tests: `ExpirationFactory`, `StockMovementFactory`, helpers `stockedExpiration()` and
  `stockQuantity()` in `tests/Pest.php`. The concurrency test is in `tests/Concurrency/`, excluded
  by default: `vendor/bin/pest --group=concurrency`.

**For Tasks 04 and 05:**
- Make the store row's `lockForUpdate()` the **first statement** of the transaction. A plain read
  before it opens the transaction's snapshot, and the local MariaDB (13.0,
  `innodb_snapshot_isolation=ON`) then fails with error 1020 when a row has changed since. Laravel
  retries it with `attempts: 3`, which hides the mistake. Concurrency tests should therefore run
  without retries.
- The controllers' `catch (Exception)` has to let `InsufficientStockException` through.
- Until those tasks are done, the old controllers change stock without writing the ledger.

**At deployment:** `php artisan migrate`, then the SQL of the appendix, once, with Tasks 04–05
already deployed. Neither was run on the local development database.
