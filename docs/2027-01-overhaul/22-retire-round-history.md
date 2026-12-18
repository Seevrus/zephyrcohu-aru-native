# Task 22 · App (+BE): retire "last 10 rounds" history (ZB-27)

**Repo:** App (BE optional) · **Closes:** ZB-27 · **Size:** S

## Goal
Remove the round history screens, now that the day-level settlement list (Task 20) and the stock
list (Task 19) cover the need.

## Business context
ZB-27: "Remélhetőleg ezzel a »nap« típusú listanyomtatással és a »hol tartok ma« nyomtatással az
utolsó 10 kör visszakeresésére már nem lesz szükség."

## Starting / resulting state
- **Start** (RN-migration Task 09): `RoundsListScreen`/`RoundsListViewModel`,
  `RoundDetailsScreen`/`RoundDetailsViewModel`, and the errands hub's "Lezárt körök" tile. The
  historical `PrintEndErrandTextBuilder` overload is now also used by Task 20.
- **Result:** both screens and their routes and tile are removed. `RoundsRepository` and the
  historical builder overload stay, because Task 20 uses them.

## Behavioral requirements
- Remove the NavHost routes, the screens, the ViewModels, their tests and the strings that
  become unused.
- The errands hub tile slot is taken by Task 19's "Készletlista" tile (or Task 20's, whichever
  lands first adds its own).
- **BE (optional):** if no App code calls `GET rounds` without `date` any more, the app-role
  `take(10)` branch in `RoundController::view_all` may stay as is (harmless). Don't change
  Integra-facing behavior.

## Testing requirements
The build, the unit tests and the remaining instrumented tests are green. Check that no
navigation path references the removed routes (grep).

## Non-goals
Any change to the settlement or stock lists.

## Depends on
Tasks 19 and 20.

## References
`ui/screens/RoundsList*.kt`, `RoundDetails*.kt`, `ErrandsScreen.kt`, `MainActivity.kt`;
`rn-migration-tasks/09-errand-history.md`.

## Status

Done (App + BE).

**App**
- Removed the "Lezárt körök" tile, the `errand_history` and `errand_history/{roundId}` routes, the
  rounds list and round details screens, their view models and tests, `RoundDetailsRoute`, their
  strings, the `tile_errands_list` string and the then unused `assignment_turned_in` icon.
- The hub now has three tiles: start, end, settlement. `ErrandsViewModel` no longer takes a
  `RoundsRepository`, so the hub no longer fetches the last 10 rounds each time it opens.
- Removed `RoundsRepository.getRounds()` and `RoundDao.getAllRounds()`, which had no caller left.
  Kept what Task 20 uses (`observeDay`, `refreshDay`, the day sync marker) and `CacheGroups.ROUNDS`
  (the round converters still mark it).

**BE** (the spec called it optional; done at the user's request)
- `GET /api/rounds` needs `date` when `scope=user` (422 on `date` without it), and the `take(10)`
  is gone, so the own rounds can never be listed all at once. Company scope is unchanged.
  Files: `ViewRoundsRequest`, `RoundController`, `RoundControllerTest` (the "latest 10" test became
  "requires a date in user scope").

**Differences from the spec**
- The spec says the historical `PrintEndErrandTextBuilder.build(round)` overload stays because Task 20
  uses it. Task 20 uses the settlement overload instead; the historical one now has no caller. It was
  left alone (out of scope, still tested) and can go in a later cleanup.
- No tile slot had to be filled: Task 20 had already added the settlement tile.

**Manual test guide**
1. Open the errands hub: three tiles, no "Lezárt körök".
2. Tap the settlement tile: the list still opens (on a round, and after it).
3. Turn the phone offline and reopen the hub: it still opens and the settlement tile still works.
4. Back from the hub returns to the main screen.

**Verification**
- BE: `RoundControllerTest` 18 passed; pint clean.
- App: ktlintCheck, detekt, `testDebugUnitTest`, `assembleDebug` and `compileDebugAndroidTestKotlin` green;
  no leftover reference to the removed routes, screens or strings (grep). Instrumented on the emulator:
  `ErrandsScreenTest`, `RoundSettlementScreenTest`, `PrintEndErrandScreenContentTest`, 13 tests, 0
  failures. The manual guide has not been run on a device.
