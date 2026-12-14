# Task 18 · App: customer email on the final sell screen (ZB-23)

**Repo:** App · **Closes:** ZB-23 (with Tasks 15–17) · **Size:** S

## Goal
On the last screen before the receipt is created, the driver sees an editable email field,
pre-filled with the customer's address. The server emails the invoice to it.

## Business context
ZB-23: "az utolsó eladási képernyőn betöltjük az ügyfél email címét egy szerkeszthető mezőben.
Erre küldi el a számlát a szerver. Utána lehet nyomtatni is, ha kell. Nem kötelező ténylegesen el
is küldeni, ha az ügyfélnek nincs email címe."

## Starting / resulting state
- **Start:** `ReviewItemsScreen`/`ReviewItemsViewModel` finalize the draft and create the receipt
  via `ReceiptRequestBuilder`. `Partner.email` exists.
- **Result:**
  - an email field on that screen, pre-filled from the partner and stored in the draft (a
    **record**);
  - it is sent as `email` on the receipt request; empty → `null`;
  - the Summary/receipt details show "Számla elküldve: …" / "Nem kerül elküldésre".

## Data requirements
- `DraftReceipt.email: String?`. The `receipts` Room table (a **record**) gains `email`, which
  needs a real migration.
- Receipt request DTO: `email`.

## Behavioral requirements
- The pre-fill happens when the partner is selected. Edits persist with the draft (the existing
  draft persistence, RN-migration Task 01c).
- Validation: empty is allowed. Otherwise it must be a syntactically valid address, with an inline
  error, and an invalid address blocks finalization.
- Receipts created offline carry the email. The server sends it on sync. The App never sends
  email itself.

## API requirements
`POST receipts` takes `data.*.email` (`nullable|string|email|max:255`, added by Task 17). An
address that fails it rejects the whole upload, so the App's validation must not be looser.

## UI/UX notes
`BorealTextInput` with an email keyboard, labelled "Számla küldése e-mailben". A helper text
explains that it may be left empty.

## Testing requirements
ViewModel: pre-fill, edit persists across process death, validation, `null` when empty. Mapper
test. Room migration test.

## Non-goals
Resending emails from the App.

## Depends on
Task 17 (server side), Task 15.

## References
`ui/screens/ReviewItemsScreen.kt`, `ReviewItemsViewModel.kt`, `SummaryScreen.kt`,
`ReceiptDetailsScreen.kt`, `domain/model/DraftReceipt.kt`, `domain/utils/ReceiptRequestBuilder.kt`.
