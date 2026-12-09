# Task 13 · BE: partner type, private persons, active flag (ZB-26, ZB-28)

**Repo:** BE · **Closes:** BE parts of ZB-26 and ZB-28 · **Size:** M

## Goal
Partners carry a type (private person or company) and an active flag. Receipts record the buyer
type. Inactive partners are invisible to the App.

## Business context
- **ZB-26:** "a partnernek van egy típusa (magánszemély vagy cég); magánszemélynél az adószám
  lehet null, de létezik adószámos magánszemély; a számla nagyjából ugyanolyan, a NAV-nak az
  Integra máshogyan küldi be; ad-hoc partnernél is támogatandó."
- **ZB-28:** "új mező: aktív, igen vagy nem; ha nem, akkor az app nem is látja a partnert."

Both change the partner contract with Integra, so they ship together.

## Starting / resulting state
- **Start:**
  - `partners` has `vat_number` (already nullable, `max:18`), `invoice_type`, `invoice_copies`
    and so on, but no type and no active flag;
  - `CreateReceiptsRequest` has a nullable `buyer.vatNumber` and no buyer type.
- **Result:**
  - `partners.type` and `partners.is_active`;
  - `receipts.buyer_type`;
  - validation and resources updated;
  - App-facing partner reads filtered to active partners.

## Data requirements
Migrations, plus backfill in the same migration (the system is off season and the data is small):
- `partners.type`: string(1), `C` company / `P` private person, default `C`.
- `partners.is_active`: boolean, default true.
- `receipts.buyer_type`: string(1), nullable for old rows, then backfilled to `C`.
- Use a PHP backed enum `PartnerType` (`app/Enums`).

## Behavioral requirements
- `CreatePartnersRequest` and `UpdatePartnerRequest`:
  - `type` (`required|in:C,P` on create, optional on update);
  - `isActive` (`boolean`, defaults to true on create);
  - `vatNumber` stays `nullable` for both types, because a private person may have one. For a
    company it is **required**; confirm in the task whether Integra ever sends companies without
    one, and if unsure keep it nullable and record the decision.
- `CreateReceiptsRequest`: `buyer.type` (`required|in:C,P`). The VAT number stays nullable.
  `FinishRoundRequest` receipts summary: add `buyer.type` too, so `round_receipts` mirror it,
  if Integra uses round receipts for NAV reporting. Ask the user; otherwise skip.
- `PartnerResource` exposes `type` and `isActive`.
- **Active filter:** every partner read served to app roles excludes `is_active = false`.
  - `PartnerController::view_all` for non-`I` senders;
  - the partners inside partner lists served to the App (`PartnerListController::view_all`
    eager loads);
  - any other App-facing partner payload (grep for `PartnerResource` usage).
  - `I` (Integra) still sees and edits all partners.

## API requirements
An Integra contract change: partner create/update/view gain `type` and `isActive`, and receipt
payloads gain `buyer.type`. The App's partner and receipt DTOs change in Task 14.

## Testing requirements
Pest:
- create/update with type and active;
- validation (bad type; a company without a VAT number per the decision);
- the App-role partner list excludes inactive partners, including inside partner lists;
- the `I` role sees inactive partners;
- a receipt with `buyer.type = P` and a null VAT number is stored;
- migration backfill defaults.

## Non-goals
App changes (Task 14). Removing `invoice_type`/copies (Task 15).

## Depends on
Nothing technically. Phase 3 in the order.

## References
`app/Models/Partner.php`, `app/Http/Controllers/PartnerController.php`, `PartnerListController.php`,
`app/Http/Requests/CreatePartnersRequest.php`, `UpdatePartnerRequest.php`,
`CreateReceiptsRequest.php`, `FinishRoundRequest.php`, `app/Http/Resources/Partner*`.
