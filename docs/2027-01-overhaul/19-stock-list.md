# Task 19 · BE + App: stock list, "where is my store at today" (ZB-25)

**Repo:** BE + App · **Closes:** ZB-25 · **Size:** M

## Goal
During a round (and, when online, outside one), a user connected to a store can see and print,
per article and expiration: the store's **opening stock** (for the day or the round), **what
moved** (loads/unloads, sales, storno, Integra corrections), and **what is available now**.

## Business context
ZB-25: "Választ ad arra a kérdésre, hogy hol tart a mai napom. Cikkenként az adott napi induló
készlet és fogyás, valamint a kurrens készlet. Lehet nap vagy kör. Ki lehet nyomtatni."

Clarified in review: it is **store-centric**. A user with a store (almost always the case), on
their first or any later round of the day, wants to know what moved in their store today and
what is available now.

## Starting / resulting state
- **Start:** Task 03's `stock_movements` ledger records every stock change, with reason and
  `round_id`. The phone holds the round's store snapshot (`StoreSessionStore`) and the round's
  local receipts (`ReceiptsStore`).
- **Result:**
  - a BE endpoint for a store's day movements;
  - the App caches that endpoint's data at round start and round finish (online moments);
  - a "Készletlista" screen with day/round toggle, offline-capable during a round;
  - a print builder.

## Data requirements
- **BE** `GET stores/{id}/stock-day?date=YYYY-MM-DD`. Allowed for `I`, or for `A`/`L1`/`L2` when
  the store is the sender's owned store or the store in use.
  - Day boundaries use `config('app.timezone')` (already `Europe/Budapest`).
  - Response per expiration with any non-zero opening, movement or current value:
    `{ itemId, articleNumber, name, expirationId, expiresAt, opening, movements: { load,
    integraUpdate, sale, storno }, current, asOf }`.
  - `opening` = current − Σ(change since day start).
  - Also returned: the list of the day's `round_id`s, with the sum per round, so the App can
    separate earlier rounds from the current one.
- **App cache** (a **cache** class): the stock-day snapshot keyed by (store, date), fetched
  **right after a successful round start** and **right after a successful round finish**.
  Outside a round, it is refetched when the screen opens online.

## Behavioral requirements
- **Round view** (offline-capable):
  - opening = the store snapshot taken at round start;
  - sold/storno = the local receipts of the current round;
  - current = `StoreSessionStore`'s current state.
- **Day view** (offline-capable during a round):
  - the cached stock-day snapshot gives the day's opening and all movements before this round
    started;
  - the current round's local receipts are added on top;
  - current = `StoreSessionStore`.
  - Outside a round: the server snapshot only (online). If offline, show the last cached one with
    its "állapot: <time>" timestamp.
- List: grouped by article (expirations inside). Rows with all zeros are hidden. Searchable.
- Print: a new `PrintStockListTextBuilder`. Header "KÉSZLETLISTA", store, user, day/round,
  timestamp, and "folyamatban lévő kör" when applicable. Columns: induló / be / ki (eladás) /
  storno / jelenlegi. Reuse `TextPadding` and the storage print's column widths. Print through
  `PrinterConnector`, as RN-migration Task 08b does.
- Entry point: a "Készletlista" tile on the errands hub (the slot freed by Task 22) and on the
  main screen while on a round.

## API requirements
The endpoint above (new; App and Integra read access).

## Testing requirements
- BE Pest: opening and movement math over a seeded day (opening balance, load, sales, storno,
  Integra update); timezone boundary at midnight; per-round breakdown; authorization (other
  user's store → 403).
- App:
  - unit tests for the round/day composition (cached day + local round receipts) with offline
    connectivity;
  - the cache is refreshed after round start and finish;
  - `PrintStockListTextBuilderTest`.
- Instrumented: toggling day/round. **Single device connected.**

## Non-goals
Stock lists for stores not connected to the user. Historical days beyond today (the endpoint
accepts `date`, but the App shows only today).

## Depends on
Tasks 03 and 05 (ledger populated by all writers), Task 11 (round lifecycle without logout).

## References
[design-stock-transactions.md](design-stock-transactions.md) §3.3; `store/…/StoreSessionStore`,
`ReceiptsStore`, `domain/utils/PrintStorageTextBuilder.kt`, `TextPadding.kt`,
`ui/screens/ErrandsScreen.kt`.

## Status

✅ Done (2026-12-14), BE + App; reworked after the first manual test (2026-12-15).

### What was built

**BE**
- `GET stores/{id}/stock-day?date=YYYY-MM-DD` (date optional, today by default, never in the
  future). Abilities `I,A,L1,L2`; `StorePolicy::viewStockDay`: the office, or the store's owner or
  current user. Another company's store is 404.
- `StockDayService`, `ViewStockDayRequest`, `StoreController::view_stock_day`. No migration.
- Response: `{data: {storeId, storeCode, storeName, date, asOf, rows: [{itemId, articleNumber,
  name, unitName, expirationId, expiresAt, opening, current, movements: {load, integraUpdate,
  sale, storno}, rounds: [{roundId, sale, storno}]}]}}`. Quantity changes are signed. `current` is
  the stock at the end of the requested day. `opening_balance` rows are not movements. Expirations
  deleted from the catalogue are left out. The endpoint returns more than the App shows, for later.

**App**
- `StockDayRepository` + `stock_days` cache table (`BorealDatabase` version 23). Refreshed after a
  round start, a round finish, and whenever the screen opens online.
- `composeStockList` (`domain/utils`), `StockListScreen`/`StockListViewModel`,
  `PrintStockListTextBuilder`.
- One **Készletlista** tile, on the main screen only, always there. It is grey with a message when
  the user has neither a round nor a store. It works offline and without a printer.
- Screen: a Nap / Kör switch (Kör is greyed out when no round is running), the store and the time
  of the data, the print section, a Mind / Változott filter, then a card per article in the style
  of the review screen: the name on top, a line per expiry with Induló, Ki and Jelenlegi.
- Which store: the round's store during a round, otherwise the store the user owns.
- "Ki" is what was sold and not cancelled (sales minus storno). Rows that never held, moved or
  hold anything are hidden; a row that started above zero stays, also when it is sold out.
- Printing follows the global print setting ("Rakjegyzék típusa": Teljes / Változások), not the
  screen's filter: Teljes prints every row, Változások those that moved. The print has the same
  three columns.

### Differences from the plan of this file
- `StoreSessionStore` is **not** used: it lives only in memory, and after a restart it is refilled
  from a cache that may or may not include the round's sales. The list is built from the server
  snapshot (minus the current round) plus the phone's own receipts.
- No search, no "Be" and "Storno" columns (decided in the first review; the data is still there).
- No tile on the errands hub.
- `asOf` is given once per response, not per row. `storeCode`, `storeName` and `unitName` were
  added for the screen and the print.
- The snapshot is one per store (the latest), not one per (store, date).

### Seen, not changed
- The sell screen still relies on `StoreSessionStore`: after a restart mid-round it can show more
  stock than the store has, because the reloaded cache does not reflect the earlier sales. See
  Task 30.

### Manual test guide

Preparation: backend running with this code, the App installed, a user with an own store, a
selected printer (or the dev file printer), no round running.

1. Main screen → **Készletlista**. The own store is listed with the day's figures. The Kör option
   is grey and does nothing.
2. Each article is a card with its name only; its expiries are lines with Induló, Ki, Jelenlegi.
3. Start a round, open the list: the Kör option works. In "Kör" Induló equals Jelenlegi.
4. Sell two items, then storno one receipt. In "Kör": Ki counts only the sale that stands,
   Jelenlegi matches the sell screen. In "Nap" the same on top of the day's earlier sales.
5. Filter **Változott**: only rows that moved remain. **Mind**: everything again.
6. Airplane mode, close and reopen the app, open the list: the same figures, with the time of the
   last download.
7. Print in both views. The paper has the same three columns. With "Teljes" in the print settings
   every row is printed; with "Változások" only the rows that moved, whatever the screen's filter.
8. Finish the round, open the list from the main screen: the day including the finished round.
9. A user with no round and no own store: the tile is grey with a message. (A user who starts a
   round on a store without an owner sees that store's list during the round.)

### Verification
- BE: `pint` clean, full Pest suite 356 passed.
- App: 752 unit tests, `ktlintCheck`, `detekt` clean. Instrumented: the stock list, main and
  errands screen tests pass on the emulator (13 of 13). The full instrumented run before the
  rework passed except one activity-close timeout in `SelectItemsScreenContentTest`, which passed
  alone.
