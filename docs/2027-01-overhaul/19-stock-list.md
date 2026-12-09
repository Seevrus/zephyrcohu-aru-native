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
    integraUpdate, sale, storno, correction }, current, asOf }`.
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
