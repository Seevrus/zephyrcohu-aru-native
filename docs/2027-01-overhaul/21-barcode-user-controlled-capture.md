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

## Status

Done (App). The multi-barcode check on a real device has **not** been run (see the guide below).

**What was built**
- `ui/components/BarcodeSelection.kt` (pure logic): `BarcodeCandidate`, `BarcodeSelection.select` (the
  box under the reticle, of several the one with the nearer centre, else the nearest within the
  threshold), `BarcodeSelection.hit` (a tap, with slop, the smallest box if several) and
  `BarcodeCommitLatch` (one commit only).
- `ui/components/BarcodeScanner.kt`: `BarcodeScanner(onBarcodeScanned, modifier)` keeps its signature, so
  `SelectItemsScreen` and `SelectItemsFromStoreScreen` are untouched. The camera is now a
  `LifecycleCameraController` with a `MlKitAnalyzer` in view coordinates, so detection is continuous and
  nothing is committed by itself. `BarcodeCaptureContent` (no camera in it) draws the cross, a thin
  outline for every barcode, a thick one for the selected, the value chip and a large round shutter.
  Shutter or a tap on an outline commits; a tap elsewhere focuses (`FocusMeteringAction` and a short ring).
  A commit freezes the overlay on the chosen box for 400 ms, then calls the callback once.
- New dependency (approved in the spec): `androidx.camera:camera-mlkit-vision` 1.6.2, on the existing
  `camerax` version.
- Strings: `scanner_aim_hint`, `scanner_shutter`.
- Added on request: a "Mégsem" (cancel) button under the scanner on both screens (reuses `dialog_cancel`). It is
  there before and after a scan, leaves the scanner without taking the code, and sits below
  "Elfogadás és vissza" once a code has been scanned. Same effect as the back key.

**My calls** (the spec left them open): the reticle is the centre of the preview; nearest-box threshold
40 dp; tap slop 16 dp; focus ring 600 ms; thin outlines light grey, the selected outline in the warning
colour (the neutral colour is too dark over a camera picture). A committed scan stays committed, as before.

**Manual test guide** (real device, a package with several barcodes close together)
1. Open the scanner (sell flow or storage flow). The cross is in the centre and the hint is at the top.
2. Hold the phone so several barcodes are in view: each gets a thin outline, and the one under the cross
   a thick one, with its value in a chip above the shutter. Move the phone: the thick outline follows
   the cross. The shutter is greyed out while no barcode is in view.
3. Nothing is taken by itself: wait a few seconds with a code under the cross.
4. Tap the shutter: the thick outline stays for a moment, then "Beolvasott kód" shows that code.
5. Open the scanner again, tap on the outline of a code that is not under the cross: that one is taken.
6. Tap on an empty part of the picture: the camera focuses there (a ring shows) and nothing is taken.
7. "Mégsem" under the picture: with or without a scanned code it closes the scanner and the item search is
   unchanged (not run on a device; the scanner branch of the two screens has no automated test).

**Verification**
- Unit: `BarcodeSelectionTest` (10 tests); ktlintCheck, detekt, `testDebugUnitTest`, `assembleDebug`,
  `compileDebugAndroidTestKotlin` green.
- Instrumented, emulator only (`ANDROID_SERIAL=emulator-5554`; the phone listed by adb was not touched):
  `BarcodeCaptureContentTest` 7 tests (shutter disabled with nothing in view; value shown and shutter
  enabled under the cross; no commit without a tap; shutter commits once, after the freeze; tap on an
  outline; tap elsewhere only focuses; a commit survives the camera moving on), and
  `SelectItemsFromStoreScreenTest` and `SelectItemsScreenContentTest` still pass. The camera layer itself
  (`CameraWithCapture`) was not exercised: the emulator has no barcodes to see.
