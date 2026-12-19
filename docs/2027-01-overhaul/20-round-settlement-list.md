# Task 20 · BE + App: round settlement list, any time and per day (ZB-24)

**Repo:** BE + App · **Closes:** ZB-24 · **Size:** M

## Goal
The "Körelszámoló lista" can be printed at any time during a round, for the round so far or for
the whole day so far, and printing it at round close becomes optional.

## Business context
ZB-24 asks for:
- the list printable at any time during the round, titled "Körelszámoló lista", with the
  timestamp and whether the round is still in progress;
- printing at close is optional;
- a day-level print for users with several rounds a day: "nap eddigi", "kör eddigi", "körzárás
  összes előző körrel". "Minden körnek van egy napja."

Review: it should work **offline if possible**. Round start and finish are online moments that
can sync the day's earlier rounds, and the current round's progress is local anyway.

## Starting / resulting state
- **Start:**
  - `PrintEndErrandScreen` prints "KÖRELSZÁMOLÁS" only at round end, and gates exit behind a
    confirmation unless printing succeeded (RN-migration Task 08b);
  - `PrintEndErrandTextBuilder` has a live branch (`ReceiptsStore`) and a historical branch (a
    fetched `Round` with its `receipts`, i.e. `round_receipts` uploaded by `finish_round`);
  - `GET rounds` caps app users at 10 rounds;
  - the round's day is `round_started`'s date.
- **Result:**
  - BE: a `date` filter on `GET rounds`;
  - App: caches today's finished rounds at round start and finish, a settlement-list screen with
    three variants, an optional print at close, and the new title and markers.

## Data requirements
- **BE:** `GET rounds?date=YYYY-MM-DD` returns **all** of the sender's rounds whose
  `round_started` falls on that date (no `take(10)`), with receipts. It uses the same sender
  filter as `view_all`. Without `date`, the current behavior is unchanged until Task 22.
- **App cache** (a **cache** class): today's finished rounds for the user. It is fetched right
  after a successful round start and right after a successful round finish. Because
  `finish_round` uploads the round's receipt summaries, the server always has every finished
  round once the finish call succeeds.

## Behavioral requirements
- **Variants:**
  - **Kör eddigi**: the current round, from local `ReceiptsStore` (offline-capable);
  - **Nap eddigi**: today's cached finished rounds plus the current round (offline-capable during
    a round);
  - **Körzárás** (at close): the closing round, optionally with all of the day's earlier rounds.
- **Print layout** (`PrintEndErrandTextBuilder`):
  - title "KÖRELSZÁMOLÓ LISTA";
  - a print timestamp line;
  - status "Folyamatban" or "Lezárva" per round;
  - multi-round prints have one section per round (header: store, start time, status) followed by
    **day totals**;
  - the existing row, cancel-pair and handover-footer logic is reused through the shared
    `PrintableReceipt` mapping;
  - the "Á/K" column per Task 02.
- **Entry points:** a "Körelszámoló lista" tile on the errands hub during a round (variant
  chooser), and the end-of-round screen (variant chooser, optional).
- **Close without printing:** the confirmation gate from RN-migration Task 08b goes away; exit is direct. Keep
  the one-shot local reset sequence (now without logout, per Task 11).
- If the day cache is missing (e.g. a reinstall mid-day while offline), "Nap eddigi" shows the
  available rounds with a note "korábbi körök nem elérhetők offline".

## API requirements
`GET rounds?date=`.

## Testing requirements
- BE Pest: the date filter returns all of that day's rounds (more than 10), only the sender's,
  with receipts; without `date` the behavior is unchanged.
- App:
  - builder tests for each variant, multi-round sections and day totals, and the status markers;
  - ViewModel tests for composing cached rounds with the live round while offline;
  - the cache refreshes after start and finish;
  - exit without printing.
- Instrumented: the variant chooser. **Single device connected.**

## Non-goals
Retiring the round history screens (Task 22).

## Depends on
Task 02, Task 11 (no logout at round end).

## References
`ui/screens/PrintEndErrandScreen.kt`, `PrintEndErrandViewModel.kt`,
`domain/utils/PrintEndErrandTextBuilder.kt`, `ui/screens/ErrandsScreen.kt`,
`data/repository/RoundsRepository.kt`; BE `RoundController::view_all`, `finish_round`;
`rn-migration-tasks/08b-print-end-errand.md`, `09-errand-history.md`.

## Status

Done (BE and App).

### What was built

**BE** (`d:\zephyrcohu-aru`)
- `GET rounds` takes a **required `scope`** (`user` or `company`) and an optional `date`
  (`yyyy-MM-dd`), validated by the new `ViewRoundsRequest`. They are independent: `date` never
  changes whose rounds come back.
  - `scope=user`: the caller's own rounds, for every role (also A+I).
  - `scope=company`: every round of the company; a caller without the I role gets **400**.
  - With `date`: all rounds that started that day, newest first, no cap. Without `date`: unchanged
    (`user` is the latest 10, `company` all).
- Tests: `RoundControllerTest` `view_all` (8 cases); the full suite is 364 passing, pint clean.

**App**
- `RoundApiService.getRounds(scope, date)`; the closed-rounds list and the day cache send
  `scope=user`.
- `RoundsRepository`: `observeDay`, `observeDaySynced`, `isDaySynced`, `refreshDay`,
  `refreshDayInBackground`. The day cache is the existing `rounds` table (no schema change); a
  `cache_metadata` row `get_rounds_day_<date>` marks that the day was fetched. It is refreshed in
  the background after a successful round start (`StartErrandViewModel`) and finish
  (`EndErrandViewModel`).
- `PrintEndErrandTextBuilder.build(settlement, printedAt)`: title "KÖRELSZÁMOLÓ LISTA", a
  "Nyomtatva" line, "Állapot: Folyamatban/Lezárva" per round. One round prints as before; several
  print a section each (oldest first), then "Nap összesen" lines and a single handover footer. The
  historical `build(round)` (closed-rounds details) stays and now uses the new title.
- `SettlementComposer` (pure) and `SettlementListSource` (reads the user, the phone's receipts and
  the cached day; offline-capable). The current round always comes from the phone's receipts; a
  cached copy of the same round id is left out, so a just-closed round is not counted twice.
- `RoundSettlementScreen` (route `round_settlement`): Kör eddigi / Nap eddigi, a "N kör, M számla"
  line, the note "Korábbi körök nem elérhetők offline." when the day was never fetched, and the
  printer. When it opens online and the day was never fetched, it fetches it.
- `PrintEndErrandScreen`: Körzárás / Előző körökkel chooser; printing is optional; the exit
  confirmation is gone and the return button always leaves directly. The reset sequence is kept.
- Errands hub: a "Körelszámoló lista" tile, enabled while on a round **and afterwards, for the last
  round's day** (see below). **The hub now opens
  offline**, and so does its tile on the main menu; Start and End are greyed out offline with a reason, the no-printer gate stays.
- `BorealToggle` (extracted from the stock list) is shared by the stock list and both new screens.

### After the round (added at the user's request)
Outside a round the same screen lists the **day of the user's last round**: "Utolsó kör" and "Egész nap",
all rounds "Lezárva", built only from the rounds the server has (the cache, fetched on opening when
the day was never synced and the phone is online; offline without a cache it says so). The phone's
own receipts are used only while a round runs and on the close screen. Older days are not
available: with Task 22 retiring the history, this is the only way to reprint, and only for that
day (a day picker was considered and not chosen).

### Deviations and decisions
- **API contract change:** `scope` is required on `GET rounds`. **Integra must send
  `scope=company`**, and the phone's closed-rounds list now shows only the user's own rounds, also
  for an A+I user (before, they saw the whole company).
- The spec's "same sender filter as `view_all`" became the explicit `scope`, at the user's request.
- Rounds have only a date, no time of day, so section headers carry the round id, store, partner
  list and status, not a start time. The "day" is the current round's `roundStarted`.
- The print time is that of the moment the text is built (screen open or choice change), not of the
  button press.
- The close-time label "Előző körökkel" is short on purpose, to fit the toggle.
- Dev file printer: the round list is named `korelszamolas_<store>_<roundId>_<date>.txt` (the round's store);
  the day list `korelszamolas_nap_<day>.txt`, because a day can span several stores.

### Manual test guide
1. Start a round, sell, open Körök, tap "Körelszámoló lista": Kör eddigi shows "Folyamatban" and
   the day's rounds are not included. Print it.
2. Switch to Nap eddigi: earlier finished rounds of today appear as sections, with "Nap összesen"
   and one signature footer.
3. Airplane mode, repeat 1 and 2: the hub still opens, Start and End are greyed out, the list still
   prints (the current round from the phone, earlier rounds from the cache).
4. Reinstall (or clear data) mid-day while offline: Nap eddigi shows the current round and the note
   that earlier rounds are not available; back online it fills in on opening.
5. Close the round: the print screen offers Körzárás and Előző körökkel; leave without printing:
   no confirmation, back on the main screen.
6. After closing the last round and returning home, open Körök, tap "Körelszámoló lista": Utolsó
   kör / Egész nap, all "Lezárva", also in airplane mode once the day was cached.
7. With an A+I user, check the day list holds only that user's rounds.

### Verification
- BE: 364 passing, pint clean. App: 786 unit tests, `ktlintCheck`, `detekt` clean.
- Instrumented, emulator only: `RoundSettlementScreenTest`, `PrintEndErrandScreenContentTest`,
  `ErrandsScreenTest`, `StockListScreenTest`, 16 of 16.
- The steps above have not been run by hand on a device yet.
