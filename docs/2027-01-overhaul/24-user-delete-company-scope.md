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
