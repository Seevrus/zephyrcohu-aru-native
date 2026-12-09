# Task 23 · BE: bulk delete of partner lists (ZB-29)

**Repo:** BE · **Closes:** ZB-29 · **Size:** S

## Goal
Integra can delete many partner lists, or all of them, in one call.

## Business context
ZB-29 asks to rework the delete endpoints for group deletion, supporting `*`. The user confirmed
(2026-12-08) that this is **needed only for partner lists**. The other delete endpoints stay
single-item.

## Starting / resulting state
- **Start:** `DELETE partner_lists/{id}` (`PartnerListController::remove_partner_list`, abilities
  `I,A`, policy `remove` = same company), with a `logs` entry.
- **Result:** `POST partner_lists/delete` additionally exists. The single delete is unchanged.

## Data requirements
None. Cascade check: `partner_partner_list` cascades on delete. `rounds` has stored
`partner_list_name` as a string, with no FK, since 2025-05, so round history is unaffected.

## Behavioral requirements
- Body `{ "data": { "ids": [1, 2, …] } }` or `{ "data": { "ids": "*" } }`, validated by a new
  FormRequest (`ids` is either the literal `"*"` or a non-empty array of distinct positive
  integers).
- Ability `I` (Integra). The single delete also allows `A`; the bulk delete deliberately does
  not.
- Runs in one transaction:
  - `"*"` → all partner lists of the sender's company;
  - an array → all must belong to the sender's company, otherwise `404`, and nothing is deleted.
- One `logs` row per deleted list (same wording as the single delete), or one summary row.
  Follow the existing style, preferring per-list rows for auditability.
- Response: `{ "data": { "deleted": <count> } }`.
- The App drops deleted lists on its next partner-list refresh. A round in progress keeps its
  cached partners (no App change).

## API requirements
New endpoint `POST partner_lists/delete` (Integra contract addition). Register it **before**
`POST partner_lists/{id}` in `routes/api.php`, so the literal `delete` segment isn't captured as
`{id}`.

## Testing requirements
Pest:
- bulk by ids;
- `*` deletes only the sender's company lists;
- a foreign id → 404 with nothing deleted;
- the `A` ability → 403;
- validation (empty array, mixed types);
- pivot rows gone and partners themselves untouched;
- round history unaffected.

## Non-goals
Bulk delete for other resources. ZB-23's PDF bulk delete is in Task 17.

## Depends on
Nothing.

## References
`app/Http/Controllers/PartnerListController.php`, `app/Policies/PartnerListPolicy.php`,
`routes/api.php`.
