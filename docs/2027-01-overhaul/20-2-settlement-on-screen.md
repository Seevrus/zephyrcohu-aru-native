# Task 20-2 · App: the settlement list on screen, before and without printing (ZB-24 follow-up)

**Repo:** App · **Closes:** ZB-24 follow-up (Task 20) · **Size:** S–M

## Goal
The two settlement screens, "Körelszámoló lista" (hub tile) and the end-of-round screen, show
what the list contains: the rounds, their invoices, the totals. Printing is an extra on top. A
user can check the list before printing it, as with the stock list (Task 19).

## Business context
Task 20 made the list printable at any time, but the screens only show "N kör, M számla" and a
print button. The content exists only on paper, so the user cannot check it, and a failed or
declined print leaves them with nothing. The stock list (Task 19) already shows its figures on
screen and prints the same figures.

## Starting / resulting state
- **Start:**
  - `SettlementListSource` emits a `SettlementPrint`: the print text, a file name and two counts.
    The structured `Settlement` (rounds, receipts) is built inside it and thrown away.
  - `PrintEndErrandTextBuilder` computes the per-round and the day totals privately, and decides
    the row order and the storno rows.
  - `SettlementPrintSection` (shared by `RoundSettlementScreen` and `PrintEndErrandScreen`) shows
    the scope toggle, the counts and the print button.
- **Result:**
  - the source also emits the structured `Settlement`;
  - the row list and the totals come from one place that both the print text and the screen use;
  - both screens show the list under the scope toggle, above the print button.

## Behavioral requirements
- **Content = print.** The screen shows the same rounds, rows, order, storno rows and totals as
  the paper for the chosen scope. Whatever the scope toggle selects changes the screen and the
  print together.
- **Per round (a card), kept compact:**
  - heading: round id and store name only (no store code, no partner list);
  - status: "Folyamatban" or "Lezárva" (the print's wording), small, next to the heading;
  - a card per invoice, as in the receipts list (`ReceiptsListScreen`), in serial order:
    - the buyer name;
    - the serial number **with the year code** (`serial/year`) and the Á/K marker on one line,
      the amount at the right;
    - a cancelled invoice has the cancelled colour (as the receipts list) and a second line with
      the cancel serial number (`serial/year`) and the "Sztornózva" label. It has no separate
      storno row on screen; the paper keeps its two rows;
    - the cards are not clickable (no link to the receipt details from here);
  - the round's totals: "Összesen (N db számla)" and "Készpénzes számlák összesen".
- **Day scope with several rounds:** the rounds oldest first, then one block "Nap összesen" with
  the cash total and "Számlázott készlet összesen: X karton, Y Ft" (the paper's footer figures).
  Totals are as on the paper (cancelled invoices count as two invoices and add no amount).
  A single round has no day block (the print has none either).
- **A round with no invoices** is shown with its heading and "Nincs számla ebben a körben".
- **Nothing to show** (no round, no data): the existing message, unchanged.
- **Offline / earlier rounds missing:** the existing "korábbi körök nem elérhetők" note stays,
  above the list.
- **Print section:** unchanged: shown only when there are invoices; the hub's no-printer gate
  stays as it is (decided: not part of this task).
- **Updates:** the list follows the data like the print does: a day synced in the background, or
  a new invoice, updates the screen.

## Data requirements
- App only. No BE change, no new endpoint, no Room change.
- `SettlementReceipt` gains `yearCode` and `cancelYearCode` (both `Receipt` and `RoundReceipt`
  have them). The print text keeps its columns; it does not print the year code.
- One shared pure model for the totals (round and day) and the invoice order, used by the print
  builder and the screen. The print keeps expanding a cancelled invoice into two rows; the screen
  shows one card. The print
  builder takes its rows and totals from it, so that screen and paper cannot drift apart. The
  historical `build(round)` of the closed-rounds details keeps working through it.
- `SettlementPrint` (or its successor) carries the `Settlement`/view next to the text.
  `SettlementUiState` carries what the screen needs.

## UI/UX notes
- Reuse the visual language of the stock list's cards (Task 19), `BorealColors`/`BorealFontSizes`
  and the existing components. The list scrolls with the rest of the screen.
- An invoice line must fit a phone width: the name wraps, the amount is right-aligned and does not.
- Cancelled cards use the same colour as the receipts list (`Magenta700`), others `Neutral`.
- On `PrintEndErrandScreen` the list sits between the success card and the print button, so
  closing the round shows the user what they are about to print.

## Testing requirements
- Unit:
  - the shared totals/order model: order by serial, cancelled invoices left out of the amounts but
    counted as two invoices, cash versus Á, day totals over several rounds, an empty round;
  - **the print text and the model agree**: the totals printed equal the model's (one test on a
    mixed fixture), and the existing `PrintEndErrandTextBuilderTest` cases
    pass unchanged;
  - `SettlementListSourceTest`: the structured settlement is emitted for each scope;
  - `RoundSettlementViewModelTest` and `PrintEndErrandViewModelTest`: the state carries the list and
    follows the scope.
- Instrumented (**single device, `ANDROID_SERIAL=emulator-5554`, never the phone**):
  `RoundSettlementScreenTest` and `PrintEndErrandScreenContentTest`: the rounds, a cancelled card (colour
  and cancel number) and the totals are visible without printing; switching the scope changes the list; the empty-round
  text.

## Non-goals
- Any change to the hub's printer gate.
- Opening a past day or another driver's rounds (Task 22 deals with the history).
- Editing or re-sending anything from the list.
- A BE change.

## Depends on
Task 20 (the screens, `SettlementListSource`, `PrintEndErrandTextBuilder`), Task 19 for the look.

## References
[20-round-settlement-list.md](20-round-settlement-list.md), [19-stock-list.md](19-stock-list.md);
`data/repository/SettlementListSource.kt`, `domain/utils/PrintEndErrandTextBuilder.kt`,
`domain/utils/SettlementComposer.kt`, `domain/model/Settlement.kt`,
`ui/screens/SettlementPrintSection.kt`, `RoundSettlementScreen.kt`, `PrintEndErrandScreen.kt`,
`StockListScreen.kt` (the cards).

## Status

✅ Done (2026-12-18), App only.

### What was built
- `Settlement.kt`: `SettlementReceipt` has `yearCode` and `cancelYearCode`. `SettlementTotals` and the
  extensions `SettlementRound.totals`, `SettlementRound.sortedReceipts`, `Settlement.sortedRounds`,
  `Settlement.dayTotals` are the one place for the totals and the order. `PrintEndErrandTextBuilder`
  uses them, so the paper is unchanged and cannot drift from the screen.
- `SettlementPrint` and `SettlementUiState` carry the `Settlement`; both view models pass it on.
- `SettlementListView` (new), shown by `SettlementPrintSection` between the summary and the print
  block, so both screens have it:
  - a heading "N. kör · store name" with the status per round;
  - a card per invoice: buyer name, `serial/year · Á|K` and the amount; a cancelled invoice is magenta
    with a second line `cancelSerial/cancelYear` and "Sztornózva"; the cards are not clickable;
  - the round totals, "Nincs számla ebben a körben" for an empty round, and, for several rounds, the
    day totals with the "Számlázott készlet összesen" quantity.

### Differences from the spec
- The day block shows the quantity as "Számlázott készlet összesen: X karton" and the amount is in the
  day total line above it, not repeated as "Y Ft".

### Manual test guide
1. Start a round, sell two invoices (one on credit), open the hub's **Körelszámoló lista**: the round
   card lists both with serial/year, Á or K, buyer, amount, and the totals. No print needed.
2. Storno one invoice: its card turns magenta, shows the cancel number and "Sztornózva"; the totals
   count it as two invoices and drop its amount.
3. Choose **Nap eddigi** after an earlier round that day: the earlier round, then this one, then the
   day totals.
4. Airplane mode: the same lists; with an unsynced day the offline note shows above them.
5. Finish the round: the close screen shows the list above the print button; **Visszatérés** leaves
   without printing.
6. Print: the paper shows the same figures as the screen.

### Verification
- App: `ktlintCheck`, `detekt` and the whole unit suite pass. Instrumented, emulator only:
  `SettlementListViewTest`, `RoundSettlementScreenTest`, `PrintEndErrandScreenContentTest`,
  `ErrandsScreenTest` (18 of 18). The manual guide has not been run on a device.
