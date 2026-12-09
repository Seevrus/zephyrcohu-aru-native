# Task 26 · App: explicit back / forward / main-menu buttons (ZB-32)

**Repo:** App · **Closes:** ZB-32 · **Size:** M

## Goal
Every screen offers clickable navigation. Terminal screens always have "Vissza a főmenübe", and
multi-step flows have explicit back and forward buttons, as in the old app.

## Business context
ZB-32: "végpontokon (pl. beállító menü, számlázás, rakodás végén) mindenképpen kellene a »vissza
a főmenübe« nyomógomb. Van is ilyened, egy helyen van, legyen mindenhol. Tekintve a sofőrök
bénázásait legjobb lenne, ha minden felületen lenne kattintható gomb a »tovább«-ra és a
»vissza«-ra is."

## Starting / resulting state
- **Start:** around 26 NavHost routes in `MainActivity.kt`. Forward actions are mostly app-bar
  icons. Back relies on gestures. Only one screen has a "back to main" button. Done last, after
  Tasks 06–22 have reshaped the screens (activation, unlock, loading tiles, stock list,
  settlement list).
- **Result:** a navigation audit table (in this file's `## Status`) listing every route with its
  back, forward and main-menu behavior, implemented with one shared component.

## Behavioral requirements
- A shared `BorealNavigationBar` (bottom) with optional **Vissza**, **Tovább** and **Főmenü**
  buttons. Each screen declares which it shows.
- **Terminal screens** (Summary, StorageSummary, PrintEndErrand / settlement list, Settings and
  its sub-screens, ReceiptDetails, the stock list): show "Vissza a főmenübe", which navigates to
  `main` with `popUpTo("main") { inclusive = false }`.
- **Flow screens** (sell: partner → items → other items → review; load: select store → items →
  review):
  - **Tovább** mirrors the existing forward action, with the same enablement rules;
  - **Vissza** equals the system back for that screen, including any existing confirmation or
    unlock side effects (e.g. abandoning a load calls `deselectStore`).
- Gesture and system back keep working and do exactly what the Vissza button does (one code
  path).
- Excluded: Activation, Unlock and the Step-up dialog (they're gates, not navigable screens).

## UI/UX notes
Large buttons, using the `BorealButton` variants (neutral for back, ok for forward). The bar
sits above the keyboard. Existing app-bar forward icons may stay, but must call the same action.

## Testing requirements
- Instrumented per flow: Tovább and Vissza traverse the flow. Főmenü from each terminal screen
  lands on `main` with an empty back stack above it. **Single device connected.**
- A unit test of the route audit table if it's encoded as data.

## Non-goals
Redesigning screen content.

## Depends on
Ideally last: after Tasks 07, 10–12, 18–22.

## References
`MainActivity.kt` (NavHost), `ui/components/BorealTopAppBar.kt`, `BorealButton.kt`, the screens
under `ui/screens`.
