# Task 24 · BE: scope user deletion to the sender's company (bug)

**Repo:** BE · **Closes:** — (bug found during ZB analysis) · **Size:** XS

## Goal
`POST users/delete` can only find and delete users of the sender's own company.

## Business context
`UserController::delete` looks the user up with `User::firstWhere(['user_name' => …])` across
**all companies**, then relies on `$this->authorize('remove', $user)`. User names are only unique
per company, so the lookup can resolve to another company's user with the same name. The
`UserPolicy::remove` company check then blocks it (403), which is safe, but **the intended user
can never be deleted**.

## Behavioral requirements
- Look the user up via `$sender->company->users()->where('user_name', …)->first()`. Not found →
  `404` (`ModelNotFoundException` is already re-thrown).
- Keep the self-delete guard and the `logs` row.
- Check `DeleteUserRequest`'s `exists:users,user_name` rule. It is also unscoped: scope it with
  `Rule::exists('users', 'user_name')->where('company_id', …)` or drop it in favour of the
  scoped lookup.

## Testing requirements
Pest: two companies each with user "kovacs"; an admin of company A deletes "kovacs" → company A's
user is deleted and company B's remains. An unknown name → 404.

## Depends on
Nothing.

## References
`app/Http/Controllers/UserController.php` (`delete`), `app/Http/Requests/DeleteUserRequest.php`,
`app/Policies/UserPolicy.php`.

## Status

✅ Done (BE only; no App change).

**What was built**
- `UserController::delete` looks the user up through `$sender->company->users()->…->firstOrFail()`. The
  self-delete guard, the `remove` policy call and the `logs` row stay.
- `DeleteUserRequest`: the unscoped `exists:users,user_name` rule became `required|string`; the scoped
  lookup replaces it.
- Tests: `tests/Feature/UserController/DeleteUserTest.php` (7). Three were red first: same name in two
  companies, a name only another company has, an unknown name.

**Wire change to know about:** an unknown user name now answers `404` (was `422`), and a name that only
another company has answers the same `404`, so it no longer shows that the name exists elsewhere.

**Manual guide (Postman, "Delete user", admin token)**
1. Two companies each with a user "kovacs". As company A's admin, `POST users/delete {"userName":"kovacs"}`
   → success; company A's "kovacs" is gone, company B's remains.
2. Repeat with a name that does not exist, or that only company B has → `404`.
3. Delete your own user name → refused (`401`), the user remains.

**Verification:** `DeleteUserTest` 7 passed; whole BE suite 389 passed; pint clean.
