# Task 15 · BE + App: every invoice is electronic; simplified printing (ZB-23)

**Repo:** BE + App · **Closes:** part of ZB-23 · **Size:** M

## Goal
Remove the paper/electronic invoice distinction and the copy logic everywhere. Every printout of
a receipt is identical: an "Eredeti" electronic invoice, printable any number of times.

## Business context
ZB-23: "mindenkinek elektronikus számlája lesz – tehát a típus eldobható. A nyomtatáson az
jelenjen meg, hogy »Ez egy elektronikus számla, ami 1 eredeti példányban készült.« … nyomtatható
0, 1, 1000, egyesével, bármennyi, de a számla elektronikus."

Review decision: there are no copies; it is always "Eredeti", and every print is the same.

## Starting / resulting state
- **Start:**
  - `invoice_type` (`E|P`) exists on `partners`, `receipts` and `round_receipts`, and in
    `CreatePartnersRequest`, `UpdatePartnerRequest`, `CreateReceiptsRequest` and
    `FinishRoundRequest`;
  - `partners.invoice_copies`/`original_copies` exist;
  - App: `InvoiceType` is used in `Partner`, `DraftReceipt`, `Receipt` and `Round`;
  - `PrintReceiptTextBuilder` prints "Eredeti: n./N példány" or "Másolat" depending on
    `Receipt.isPrinted` and the partner's copies, and prints "elektronikus"/"papír alapú";
  - `PrintEndErrandTextBuilder` no longer reads `invoiceType` after Task 02.
- **Result:** all of the above are removed. The receipt print always carries the fixed
  electronic-invoice wording and is the same on every print.

## Data requirements
- **BE migrations:** drop `invoice_type` from `partners`, `receipts` and `round_receipts`. Drop
  `partners.invoice_copies`/`original_copies`. Data loss is acceptable (off season); Integra is
  informed by the user.
- **App:**
  - remove `InvoiceType` from the DTOs and domain models;
  - the `receipts` table (**record**) needs a real Room migration to drop the column;
  - the draft receipt (DataStore **record**) must tolerate the removed field when decoding.
- **`Receipt.isPrinted`:** find every reader. If it only drove the copy/original text, remove it
  (another real migration). If something else reads it (e.g. a print-status indicator in the
  receipt list or details), keep it, but it must no longer affect the print text. Record the
  finding in `## Status`.

## Behavioral requirements
- The receipt print header/footer: replace the original/copy line and the
  "elektronikus/papír alapú" wording with the fixed text "Ez egy elektronikus számla, ami 1
  eredeti példányban készült." (exact wording; the user may refine it later). Placement follows
  where the copy line used to be, within `ROW_WIDTH` (67).
- Storno prints follow the same rule.
- `PrintSection` reprint: the same text every time.
- BE validation: remove the `invoiceType`/`invoiceCopies` rules. Requests that still send them
  are fine (unknown keys are ignored), but the App stops sending them.

## API requirements
Integra contract change: `invoiceType`, `invoiceCopies` and `originalCopies` disappear from
partner and receipt payloads.

## Testing requirements
- BE: updated feature tests for the partner and receipt endpoints without these fields; migration
  runs on the test DB.
- App:
  - `PrintReceiptTextBuilderTest` updated (one variant, identical output for first print and
    reprint, storno variant);
  - Room migration test;
  - draft decode tolerance test;
  - `PrintEndErrandTextBuilderTest` still green.

## Non-goals
PDF and email (Tasks 16–18).

## Depends on
Tasks 02 and 14 (avoids two concurrent migrations of the same record tables).

## References
`domain/utils/PrintReceiptTextBuilder.kt` (≈ lines 81–86, 150–156), `domain/model/*`,
`ui/components/PrintSection.kt`; BE requests listed above.

## Manual test guide

Needs the backend migrated (`php artisan migrate`), a phone user on a round, and the file printer or a
Datecs printer.

1. **Cash sale:** sell to a partner with 0 payment days, with a total that is not a multiple of 5 Ft. The
   total is rounded, and the print shows "Fizetés: Készpénz" and the "Kerekítés" line.
2. **Transfer sale:** sell to a partner with payment days. The total is not rounded and there is no
   "Kerekítés" line.
3. **The print:** one copy per print. The serial number line ends in "Eredeti", and "Ez egy elektronikus
   számla, ami 1 eredeti példányban készült." stands just above "KÖSZÖNJÜK A VÁSÁRLÁST!".
4. **Print screen:** no invoice format line and no copy count.
5. **Reprint:** print the same receipt again from Számlák. The text is identical.
6. **Storno:** cancel a receipt and print it. Same "Eredeti" and sentence.
7. **New partner:** sell to a hand-entered partner; the sale is rounded.
8. **Round finish:** finish the round; it is accepted.

## Status

Done (2026-12-14). BE + App.

**Backend**
- Migration `drop_invoice_type_and_copies`: `invoice_type` leaves `partners`, `receipts` and
  `round_receipts`; `invoice_copies` leaves `partners`. `original_copies` was never a column.
- The fields are gone from the requests, controllers, resources, models, factory and Postman collection.
  Requests that still send them are accepted and the values ignored.
- Integra: `invoiceType` and `invoiceCopies` are no longer returned or required.

**App**
- One body per print. The serial number line ends in "Eredeti"; the electronic-invoice sentence is in the
  footer above the thank-you line (user's placement, to be refined after testing). Storno is the same.
- **5 Ft rounding follows the payment:** cash sales (`paymentDays == 0`) are rounded, transfers are not.
  It used to follow the paper invoice type.
- `InvoiceType`, `invoiceCopies`, `copyCount` and `receiptFormatLabel` are removed. The print screen no
  longer shows the invoice format or a copy count.
- **`Receipt.isPrinted`:** its only readers drove the copy/original text, so it is removed, with its DAO
  query and store method.
- `ReceiptDatabase` is version 2 (`AutoMigration` with two `@DeleteColumn`s, schema `2.json`);
  `BorealDatabase` is version 22. The migration is checked against the schema only, as no phone holds
  receipts. A draft stored with `invoiceType` still restores.

**For Task 16:** the print takes the payment method from the phone's partner record (`paymentDays`); the
server needs its own source for it.

Verified: backend tests including concurrency, and Pint; app unit tests, `ktlintFormat`, `detekt`, and
the instrumented tests
on the emulator. The user walked through the manual test guide above: passed.
