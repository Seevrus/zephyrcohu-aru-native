# Task 07 · App: loading item selection as article tiles (ZB-21)

**Repo:** App · **Closes:** ZB-21 (together with 04 and 06) · **Size:** M

## Goal
The loading item-selection screen looks and behaves like the sell flow's item selection: one
tile per article, with its expirations in an expandable section.

## Business context
ZB-21: "a tételkiválasztási képernyő legyen hasonló az eladáshoz: egy csempe az egy cikk, és
lenyílóan ott vannak a lejáratok. Itt a nulla lejárat még megjelenhet." The current screen lists
one flat row per article × expiration batch, which is long and hard to scan.

## Starting / resulting state
- **Start:** `SelectItemsFromStoreScreen` renders a flat list of `StorageListItem` rows (item ×
  batch), each an accordion with a `QuantityStepper`, and has search plus barcode scanning.
- **Result:**
  - a list of article tiles, filtered by Task 06's visibility function;
  - expanding a tile shows each expiration with its primary and driver's-store quantities and a
    stepper clamped per Task 06;
  - a tile summarises its pending net change.

## Data requirements
Group the existing `StorageListItem`s by article in the ViewModel's UiState. The persisted shape
in `StorageSessionStore` stays per-expiration, so no record migration is needed.

## Behavioral requirements
- Tile header: article name, article number, the summed driver's-store quantity, and a badge
  with the net pending change (if any).
- Search and barcode work as today. A barcode that matches an expiration expands its article
  tile and scrolls to it. An article-level barcode expands the tile.
- Highlighting (`Blue400` changed / `Warning` / `Neutral`) moves to tile level (any expiration
  changed) and stays at row level inside.
- Zero-quantity expirations are shown inside a visible tile.
- The expand/collapse state is UI-only, not persisted.

## UI/UX notes
Reuse the sell flow's tile composables from `SelectItemsScreen` where they fit (extract a shared
component instead of copying, if the shapes match). Reuse `QuantityStepper`, `BorealSearchField`
and `BarcodeScanner`, with no new visuals. Add screenshots to `## Status` when done.

## Testing requirements
- ViewModel: grouping, the tile net-change sum, barcode-to-tile resolution.
- Compose instrumented tests (**single device connected**, see `CLAUDE.md`):
  - tiles render;
  - expanding shows the expirations including zeros;
  - stepper bounds hold;
  - a hidden article stays hidden.

## Non-goals
Barcode capture changes (Task 21).

## Depends on
Task 06.

## References
`ui/screens/SelectItemsFromStoreScreen.kt`, `SelectItemsScreen.kt` (tile pattern),
`domain/model/StorageListItem.kt`.

## Status

✅ Done (2026-12-11). 530 unit tests, `ktlintCheck` and `detekt` pass. The instrumented tests of both
item selection screens pass on an emulator (the other instrumented tests were not run). Not tried
with a real scanned barcode.

**Built**
- `StorageArticle` and `SelectItemsFromStoreUiState.articles` (replaces `displayItems`). A search
  match on any expiration shows the whole article.
- Barcodes match as when selling: the query is part of article barcode + expiration barcode.
  `onBarcodeScanned` also expands the found tiles.
- Shared `ui/components/ExpandableItemTile` (used by both item selection screens) and `StepperRow`
  (the −/field/+ of `QuantityStepper` and of the signed loading stepper).
- A missing own quantity now counts as zero for the `Warning` colour.
- Added on request: names sort in Hungarian order (`domain/utils/HungarianOrder.kt`) on both item
  selection screens and the loading review.

**Screenshots** (sample data):
[tiles](screenshots/07-loading-tiles.png), [expanded](screenshots/07-loading-tile-expanded.png).
