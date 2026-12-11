# Task 29 · App: loading review looks like the sell review

**Repo:** App · **Closes:** — (follow-up of ZB-21, Task 07) · **Size:** S

## Goal
The loading review shows its lines in the same style as the sell review.

## Business context
Task 07 made loading's item selection look like selling. The review screen that follows was not part
of it.

## Starting / resulting state
- **Start:** `ReviewStorageChangesScreen` shows a flat card per item and expiration, in the default
  font, with everything always visible. Both barcodes share one line, which likely squeezes the
  "Vonalkód:" label (not checked on a device).
- **Result:** cards like `ReviewItemAccordion` in `ReviewItemsScreen`: name and expiration in a header
  strip, a divider, the same fonts, spacing and corners, tap to expand.

## Behavioral requirements
- Still one card per item and expiration, with the current order and footer total.
- Always visible: loaded quantity and stock after loading.
- Expanded: article number and barcodes, each barcode on its own line.
- Extract the shared card from `ReviewItemsScreen` instead of copying it.
- Nothing can be edited here, as today.

## UI/UX notes
No new visuals. Add screenshots to `## Status` when done.

## Testing requirements
Compose instrumented test (**single device connected**): a card shows both quantities, and expanding
it shows the article number and barcodes. The existing sell review tests keep passing.

## Non-goals
Send, cancel and navigation buttons (Task 26).

## Depends on
Task 07.

## References
`ui/screens/ReviewStorageChangesScreen.kt`, `ReviewItemsScreen.kt`.
