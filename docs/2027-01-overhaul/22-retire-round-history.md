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
