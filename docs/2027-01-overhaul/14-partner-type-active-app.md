# Task 14 · App: private-person partners and active filtering (ZB-26, ZB-28)

**Repo:** App · **Closes:** ZB-26, ZB-28 (with Task 13) · **Size:** M

## Goal
The App can invoice private persons, including ad-hoc ones without a tax number, and never shows
partners that Integra deactivated.

## Business context
See Task 13. For the driver, the invoice looks "nagyjából ugyanolyan". The differences: the
buyer may have no tax number, and the receipt carries the buyer type for Integra's NAV
reporting.

## Starting / resulting state
- **Start:**
  - `Partner` has no type;
  - the add-partner flow (tax-number search via NAV, plus manual add) assumes a company;
  - `ReceiptRequestBuilder` sends `buyer.vatNumber`;
  - the partner cache is refreshed per Task 10 of the RN migration.
- **Result:**
  - `Partner.type` exists;
  - ad-hoc partner creation supports a private person (VAT number optional);
  - the receipt request carries `buyer.type`;
  - the print builder omits the buyer tax line when it's null;
  - the cache drops partners that are no longer served.

## Data requirements
- Partner DTO and domain model gain `type` (`COMPANY|PRIVATE_PERSON`) and `isActive`. Partners
  are a **cache**, so per the 03f rules a shape change degrades to a refetch, and no migration is
  needed.
- The draft receipt (DataStore **record**) and the `receipts` Room table (**record**) gain
  `buyerType`. Write a **real Room migration**; existing rows default to `COMPANY`.
- **Cache replacement:** on a partner refresh, partners absent from the response must be
  removed from Room, not left over from an upsert. Verify the current DAO behaviour and fix it if
  needed. This is what makes "the app doesn't see the inactive partner" true.

## Notes from Task 13
- Finishing a round also requires `buyer.type` on every receipt of the summary (`FinishRoundReceiptBuyerDto`),
  not only the uploaded receipts. The receipt and round payloads return it.
- `PartnerDao.insertPartners` only upserts, so a deactivated partner stays in Room until the cache is
  replaced.
- A partner with `type` `C` always has a VAT number when it is created or changed; older rows may not.

## Behavioral requirements
- Add partner (`AddPartnerScreen`/`AddPartnerViewModel`):
  - a type selector (Cég / Magánszemély);
  - for a private person, the tax-number field is optional and NAV search is not offered (it
    finds companies only);
  - the other required fields are unchanged.
- Partners from the tax-number search are `COMPANY`.
- `ReceiptRequestBuilder` sends `buyer.type`.
- `PrintReceiptTextBuilder`: no buyer tax-number line (or an empty value) when the VAT number is
  null. Follow how the builder handles other optional buyer fields, so the column layout stays
  intact.
- Defensively, partner lists also filter out `isActive == false`, even though the BE already
  filters.

## API requirements
Partner DTO `type`, `isActive`; receipt request `buyer.type` (Task 13).

## UI/UX notes
Use `BorealDropdown` or a two-option toggle for the type. Strings: "Cég", "Magánszemély",
"Adószám (opcionális)".

## Testing requirements
- Mapper tests for the new fields.
- Room migration test for `receipts.buyerType`.
- AddPartner ViewModel: private-person validation, VAT optional, NAV search hidden.
- `PrintReceiptTextBuilderTest`: a private buyer without a VAT number keeps all row widths.
- Partner-cache replacement test.

## Non-goals
Removing `invoiceType` and copies (Task 15).

## Depends on
Task 13.

## References
`ui/screens/AddPartnerScreen.kt`, `AddPartnerViewModel.kt`, `SelectPartnerViewModel.kt`,
`domain/model/Partner.kt`, `domain/utils/ReceiptRequestBuilder.kt`, `PrintReceiptTextBuilder.kt`,
`data/local/dao/*Partner*`; `rn-migration-tasks/03f-persistence-durability-classes.md`.

## Manual test guide

Needs the backend with Task 13 migrated, and a phone user with the `NP` role, on a round.

1. **Private person without a tax number:** Árulevétel → + → Kézi megadás → Magánszemély. Leave the tax
   number empty, fill the delivery data, add an item and finalize. The sale is accepted, and the printed
   buyer block has no "Adószám".
2. **Private person with a tax number:** as above, with a number; it is printed.
3. **New company:** Cég refuses an empty tax number. From the tax-number search there is no type selector.
4. **Two new partners in one round:** both sales are accepted and both receipts open from Számlák.
5. **Listed partner:** sell as before; an order can still be added.
6. **Round finish:** finish the round that has these sales; it is accepted.
7. **Deactivate** a partner in Integra (`isActive: false`), then open Árulevétel again after five minutes
   (the partner cache): the partner is gone from both tabs. Reactivate it and it returns.

## Status

Done (2026-12-14). App only.

- `PartnerType` (`C`/`P`) on partners and on the receipt buyer; `buyer.type` is sent with receipts and with
  the round summary.
- Add partner has a Cég / Magánszemély toggle, hidden when pre-filled from the tax-number search. A
  private person needs no tax number.
- Partners carry `isActive`; the partner and partner-list caches are replaced instead of upserted, and
  partner selection leaves inactive ones out. `BorealDatabase` is version 21.
- **Fixed on the way:** a partner added by hand could not be sold to at all (items could not be confirmed,
  and the server answer would not have decoded). As in the old web app it now gets a temporary
  `partnerId` and empty codes, gets no order, and its receipt is never matched to a listed partner.
- **Deviation:** no Room migration for `receipts`. The buyer is one JSON column, so old rows and drafts
  read as `COMPANY` through the field default.

Verified: unit tests, `ktlintFormat`, `detekt`, and the instrumented tests on the emulator, including a
sale to a private person against an in-memory server (`AdhocSaleFlowTest`). The manual test guide above
has not been walked through against the real backend.
