# Task 21 · App: user-controlled barcode capture (ZB-22)

**Repo:** App · **Closes:** ZB-22 · **Size:** M

## Goal
When several barcodes are close together on a package, the user chooses which one is read.
Nothing is committed until the user taps.

## Business context
ZB-22: "Akkor tudna ez jól működni, ha a beolvasás manuális lenne: ráfókuszál, koppint → a
leolvasó csak ekkor próbál matchelni a kódra."

Review detail: some packaging has **several barcodes next to each other**. The scanner commits
an arbitrary one before the user has aimed at the right code.

## Starting / resulting state
- **Start:** `ui/components/BarcodeScanner.kt` binds CameraX `Preview` and `ImageAnalysis`,
  runs ML Kit, and commits `barcodes.firstNotNullOfOrNull { it.rawValue }` from the first frame
  that has any barcode (`hasScanned` latch).
- **Result:**
  - a centre reticle;
  - all detected barcodes outlined;
  - the code under the reticle highlighted with its value shown;
  - a shutter button commits the highlighted code, and tapping an outline commits that code;
  - tapping elsewhere focuses;
  - a brief freeze-frame confirms the choice.

## Data requirements
None.

## Behavioral requirements
- **Detection is continuous; committing is manual.**
  - Each analyzed frame replaces the current detection set (value + bounding box in **preview
    view coordinates**).
  - The "selected" candidate is the barcode whose box contains the reticle centre; if none,
    the one nearest to it within a threshold.
- **Shutter button:** enabled only when a candidate exists. It commits that candidate's value.
- **Tap on an outline:** commits that barcode. **Tap elsewhere:** CameraX `FocusMeteringAction`
  at that point (tap-to-focus), with a short focus ring.
- **After commit:** freeze the preview overlay on the chosen box for ~400 ms, then invoke
  `onBarcodeScanned(value)` once. The existing single-commit latch semantics are kept.
- **Coordinate mapping:** use CameraX `MlKitAnalyzer` with `COORDINATE_SYSTEM_VIEW_REFERENCED`
  bound to the `PreviewView` controller, which yields boxes already in view coordinates.
  **Approved dependency: `androidx.camera:camera-mlkit-vision`** (version-aligned with the
  existing CameraX artifacts in `gradle/libs.versions.toml`).
- Callers (`SelectItemsScreen`, `SelectItemsFromStoreScreen`) keep the same callback API.

## UI/UX notes
- Overlay drawn with Compose `Canvas` over the `AndroidView`:
  - non-selected outlines are thin `BorealColors` neutral;
  - the selected one is thick primary;
  - the value appears in a chip above the shutter.
- The shutter is a large round button at the bottom (it is used with gloves or in a moving van).
- Strings: "Célozza a kódot a keresztre, majd koppintson".

## Testing requirements
- Unit-test the pure selection logic (boxes + reticle point → candidate; empty; overlapping;
  nearest within threshold) and the commit latch.
- Instrumented: the shutter is disabled with no detection. The callback fires once after commit
  (feed a fake analyzer result). **Single device connected.**
- A manual check on a real device with a multi-barcode package. Note the result in `## Status`.

## Non-goals
Changing how a scanned value is matched to items.

## Depends on
Nothing.

## References
`ui/components/BarcodeScanner.kt`, `ui/screens/SelectItemsScreen.kt`,
`SelectItemsFromStoreScreen.kt`, `gradle/libs.versions.toml`.
