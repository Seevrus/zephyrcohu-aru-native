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

## Status

✅ Done (App only).

**What was built**
- New shared `ui/components/ReviewAccordionCard` (header strip with title and optional trailing title, divider,
  always-visible summary, expandable content, scroll into view on expand) and `ReviewRow`, extracted from
  `ReviewItemsScreen`. The sell review's item card and its extra-item card are thin callers now, which also
  removed the header code that was copied between them. Their look and behaviour are unchanged.
- The loading review uses the same card: name and expiry in the header, "Rakodott mennyiség:" and
  "Rakodás utáni készlet:" always visible, the article number and the barcodes after a tap. Still one card per item
  and expiration, same order, same footer total, nothing editable. Spacing and the banners follow the sell review.
- Expanded state is local to the screen (`rememberSaveable`), no ViewModel change.

**Decisions (not in the spec)**
- The two barcodes are labelled "Termék vonalkódja:" and "Lejárat vonalkódja:" (one "Vonalkód:" label twice would
  be ambiguous). An empty barcode has no row. The old combined "Vonalkód:" string is gone.

**Manual guide (device)**
1. Load: pick two items, open the review. Cards are collapsed: name and expiry in the strip, the two quantities below.
2. Tap a card: it turns green and shows the article number and each barcode on its own line. Tap again: it closes.
3. The footer total and the confirm arrow are as before; confirming still sends.
4. Compare with a sell review: fonts, spacing and corners match. Check the barcode lines on a long number
   (the old single line squeezed the label, not checked on a device then either).

**Verification:** ktlintCheck, detekt, the whole unit suite, `assembleDebug`, `compileDebugAndroidTestKotlin` green.
New `ReviewStorageChangesScreenContentTest` (6) was seen failing first (3 of 6 on the old flat card), then passing.
Emulator only: it and the untouched `ReviewItemsScreenContentTest` (25) pass, 0 failures.

**Screenshots** (device run, added by the user): see `29-manual-test-cases/`
(`Screenshot_2026-12-19-20-33-34-249_com.zephyr.boreal.jpg`, `Screenshot_2026-12-19-20-38-27-421_com.zephyr.boreal.jpg`).
I did not run the manual guide myself.
