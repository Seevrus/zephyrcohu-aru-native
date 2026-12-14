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

## Manual test guide

The backend needs Task 17 (`php artisan migrate`, mail settings). Install with `gradlew installDebug`.

1. In Integra or the database, give one partner an email address and leave another without.
2. Sell to the partner with an address. On the review screen the field above the items holds it.
3. Change it to `abc@`: the error shows and "Véglegesítés" is disabled. Fix it, or clear it.
4. Edit the address in the middle and check that the cursor stays put.
5. Kill the app, open it and return to the sale: the edited address is still there.
6. Finalize. The summary shows "Számla küldése e-mailben: …".
7. `php artisan queue:work --stop-when-empty`: the mail arrives at the edited address.
8. Sell to the partner without an address: the summary shows "Nem kerül elküldésre", no mail.
9. Cancel the first receipt and run the worker: the storno arrives at the same address.
10. Upgrade check: install this build over the previous one on a phone that has receipts. They are
    still listed, each with "Nem kerül elküldésre".

## Status

**Done** (2026-12-14).

- Review screen: the field above the items, pre-filled from the partner when it is selected, kept
  in the draft, sent trimmed as `email` (left out when empty).
- Validation: empty or a plain ASCII `name@domain.tld` (`domain/utils/EmailAddress.kt`), stricter
  than the server's rule. An invalid address disables finalizing. A partner address that fails it is
  still pre-filled and has to be fixed or cleared.
- Summary and receipt details: "Számla küldése e-mailben: …" or "Nem kerül elküldésre", from the
  server's response.
- `receipts` record: version 3 adds `email` (`AutoMigration(2, 3)`).

**Differences from the spec**

- The line does not say "Számla elküldve": the server mails on a schedule and the app never learns
  the outcome.
- "Offline receipts carry the email" does not apply: finalizing needs a connection.

**Verified**: 725 unit tests, ktlint, detekt; on the emulator 152 instrumented tests (among them the
2 → 3 migration), then `PrinterConnectorContentTest` (7), which an emulator crash had cut short.
Manual test (user, 2026-12-14): passed on the phone.

**After the manual test**: once the receipt is sent, the hint under the disabled field is gone; with
an empty field it reads "Nem kerül elküldésre". The review screen tests (22) were rerun.
