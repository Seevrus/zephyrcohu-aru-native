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
