# Task 02 · App: "Á/K" column on the end-of-round print uses the payment method

**Repo:** App · **Closes:** — (bug found during ZB analysis) · **Size:** XS

## Goal
The settlement printout marks each receipt as transfer ("Á", átutalás) or cash ("K", készpénz)
according to its **payment method**, not its invoice type.

## Business context
`PrintEndErrandTextBuilder` (≈ line 153) decides `"Á"`/`"K"` from
`invoiceType == ELECTRONIC`. Payment method is defined by `paymentDays > 0` (transfer) vs `0`
(cash) everywhere else: `PrintReceiptTextBuilder`'s "Átutalás"/"Készpénz" line, its cash-rounding
condition, and the builder's own `cashAmount` total. An electronic invoice paid in cash is
therefore printed as "Á" while counted as cash.

## Starting / resulting state
- **Start:** the column comes from `invoiceType`.
- **Result:** the column comes from `paymentDays > 0`, in both the live and the historical
  `build` overloads (via the shared `PrintableReceipt` mapping).

## Data requirements
`PrintableReceipt` needs `paymentDays` (already present). After this task the builder no longer
reads `invoiceType`, which makes Task 15's removal of `invoiceType` simpler.

## Behavioral requirements
- `paymentDays > 0` → `"Á"`, else `"K"`.
- Cash totals are unchanged (they already use `paymentDays`).

## API requirements
None.

## Testing requirements
`PrintEndErrandTextBuilderTest`: an electronic invoice with cash payment prints `"K"`; a paper
invoice with payment days prints `"Á"`. Check both overloads.

## Non-goals
Removing `invoiceType` (Task 15).

## Depends on
Nothing.

## References
`domain/utils/PrintEndErrandTextBuilder.kt`, `PrintReceiptTextBuilder.kt` (≈ lines 217, 242).

## Status

✅ Done (2026-12-09).

- `PrintEndErrandTextBuilder` prints "Á" when `paymentDays > 0`, else "K". `invoiceType` is gone
  from its `PrintableReceipt` and both mappings, so Task 15 has nothing left to change in this
  builder (its test helpers still pass `invoiceType` to `Receipt`/`RoundReceipt`).
- Tests cover both overloads. The old test that expected "Á" for any electronic receipt was
  replaced.
- `ktlintFormat`, `detekt` and `testDebugUnitTest` pass. Not checked on a printer.
- Also fixed on request: `PrintReceiptTextBuilder` printed "Készpénz;". The extra character
  overflowed the 29-wide payment field, so cash receipts cut the paid date to "2026-0...". The
  payment line is now exactly 67 characters for both payment methods, with a test for each.
