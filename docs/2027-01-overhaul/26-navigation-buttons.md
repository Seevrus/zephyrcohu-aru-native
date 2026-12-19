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

## Status

**Done (App only), redesigned with the user.** The spec's bottom `BorealNavigationBar` (Vissza / Tovább / Főmenü) is
**not** built. The user decided it overreaches: the sell, load and errand-end screens already have a good
"return to start" button. What was built instead: a **back arrow in the top app bar**, next to the existing forward arrow,
that does exactly what the back gesture does on that screen (the same lambda feeds the `BackHandler` and the arrow).
Screens with a terminal or cancel button get no arrow.

- `BorealTopAppBar` takes an optional `onNavigateBack`. Null shows nothing. The arrow is 32 dp, white, with the
  description "Vissza" (`navigation_back_description`), icon `drawable/arrow_back.xml` (added by the user).
- Two screens whose back depends on state use pure functions in `ui/screens/BackAction.kt`:
  `reviewStorageChangesBack` and `reviewItemsBack`.
- Small fixes: the forward arrow on the loading review is now 32 dp like the others; `change_secret_title` is
  "PIN-kód / minta" so the title can centre.

**Route audit**

| Route | Arrow | Action |
|---|---|---|
| activation, unlock, app_locked, secret_setup (first set-up), main | no (gates / root) | – |
| summary, storage_summary, print_end_errand | no (terminal button) | – |
| select_items_from_store | no ("Elhagyás") | – |
| select_store, settings, print_settings, stock_list, receipts, receipt_details, round_settlement, errands, start_errand, end_errand, select_partner, search_partner_nav, discounts, select_other_items | yes | `popBackStack` |
| review_storage_changes | yes, hidden while saving | outcome unknown → main menu, else `popBackStack` |
| secret_setup?change=true | yes | step ENTER/CONFIRM and not busy → back to the choice, else `popBackStack` |
| add_partner | yes | modified → exit warning, else `popBackStack` |
| select_items (sell) | yes | closes the scanner, else the exit warning |
| review_items | yes, hidden once sent successfully | unsent → `popBackStack`; sent with errors → cancel dialog |

**Verification:** ktlintCheck, detekt, the whole unit suite (new `BackActionTest`, 6), `assembleDebug` and
`compileDebugAndroidTestKotlin` green. Emulator only: `BorealTopAppBarTest` (new, 2), two new tests each in
`ReviewStorageChangesScreenContentTest` and `ReviewItemsScreenContentTest`, plus `SelectItemsScreenContentTest`,
`SettingsScreenTest`, `ErrandsScreenTest`, `SelectStoreScreenTest`, `SelectPartnerScreenTest`,
`PrintSettingsScreenTest`, `NavigationTest`: 60 tests, 0 failures. Not seen red first: I wrote the tests before the
code, but did not run them against the old code. The screens other than the two above only pass the lambda to the
shared bar and are covered by the manual guide, which I did not run.

**Manual guide**
1. For each "yes" screen above: open it from the main menu, tap the arrow, and check you land where the back gesture lands.
2. Sell: select partner → items → tap the arrow (exit warning; Igen returns to the main menu) → again in the scanner (closes it).
3. Sell review: unsent → arrow goes back to the items. After a send with errors → arrow opens the cancel dialog. After success → no arrow.
4. Load review: arrow goes back; the forward arrow is the same size as on the previous screens.
5. Settings → PIN-kód / minta: title is centred, arrow shows; on the second step the arrow returns to the choice.
6. Add partner: edit a field, tap the arrow → exit warning.
