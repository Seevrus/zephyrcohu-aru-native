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

## Status

Done (BE only).

**What was built**
- `POST /api/partner_lists/delete` (ability `I` only), registered before `POST /{id}`.
  Body `{ "data": { "ids": [1, 2] } }` or `{ "data": { "ids": "*" } }`; answer
  `{ "data": { "deleted": <count> } }`.
- `DeletePartnerListsRequest`: `ids` is the string `*`, or a non-empty array of distinct integers >= 1 (422
  otherwise), the same shape as the PDF bulk delete of Task 17.
- `PartnerListController::remove_partner_lists`: `*` takes all the lists of the sender's company; an array
  goes through the company's lists with `findOrFail`, so one id that is unknown or another company's gives
  404 and nothing is deleted. The deletes and one `logs` row per list ("Removed partner list {id}", the
  single delete's wording) run in one transaction. `*` with no lists is 200 with `deleted: 0`.
- The single `DELETE partner_lists/{id}` is unchanged (still `I` and `A`).
- The Postman collection has a "Bulk Remove Partner Lists" request.

**Difference from the spec**: none in behaviour. The 404 comes from `findOrFail` rather than a per-list policy
call, because the controller's catch block would turn any other exception into a 400, and the company-scoped
query is the same check as the `remove` policy.

**Manual test guide** (Integra, or Postman on a test company)
1. Create three partner lists. `POST /api/partner_lists/delete` with two of their ids: `deleted: 2`, the third
   stays in `GET /api/partner_lists`.
2. The same call with an id that does not exist (or another company's): 404, and the own ids in the call are
   still there.
3. With `"ids": "*"`: all lists of the company go; another company's stay.
4. With an App (`A`) token: 403.
5. After 1 or 3, the App's next partner-list refresh no longer shows the deleted lists; a round in progress
   keeps working with its cached partners.

**Verification**
- Pest `BulkDeleteTest`: 16 tests (by ids; star only for the company; star with none; foreign and unknown id;
  `A` is 403; six malformed bodies; memberships gone while the partners and a round's `partner_list_name`
  stay; one log row per list; the literal `delete` is not an update of a list; the single delete still works
  for `A`). Pint clean.
- Whole BE suite: 382 passed.

**A flaky test found on the way, and fixed (separate BE commit)**
On the first full run `ActivateDeviceTest` failed once. It was a real bug, not a flaky clock:
`DeviceAuthService::issueSession` did `$user->update(['last_active' => now()])`, but `last_active` is not in
`User::$fillable`, so the write was silently dropped. A phone session started by activation, refresh or unlock
therefore did not stamp `last_active`: a user who never had one got `lastActive: null` (the App cannot parse a null,
the very thing the Task 10 note says the BE prevents), and an old value stayed old. The three tests only passed
because the factory sets `last_active` to the real now, which equals the frozen second unless a second boundary falls
between the test setup and the freeze (about 1 run in 4, 6 of 25 when I repeated it).
- Fix: `issueSession` assigns and saves. That exposed a second thing: with a Carbon in memory the resource sent
  `2026-12-18T21:04:14.000000Z` instead of the `Y-m-d H:i:s` string the App has always had (and an hour off), so
  `UserResource` now formats `lastActive` explicitly.
- New tests that cannot pass by coincidence: activation of a user with no `last_active`, and a refresh for a user whose
  `last_active` is an hour old. The three old tests failed 6 of 25 runs before and 0 of 25 after.
