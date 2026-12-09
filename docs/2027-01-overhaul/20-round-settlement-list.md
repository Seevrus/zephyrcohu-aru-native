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
