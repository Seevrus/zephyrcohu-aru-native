# Task 25 · App: file printer available to everyone (ZB-30)

**Repo:** App · **Closes:** ZB-30 · **Size:** S

## Goal
Every user can choose "print to file" as their printer, with a clear warning while it is
selected.

## Business context
ZB-30: "A fájlnyomtató legyen mindenki számára elérhető opció. Egy figyelmeztetés jelenjen meg,
ha kiválasztjuk / ki van választva, de ettől még legyen elérhető. Jól jöhet."

## Starting / resulting state
- **Start** (RN-migration Task 03b):
  - `BluetoothHelper.getPairedDevices(isDev)` adds the "Dev Test" entry
    (`BorealPrinter.DEV_PRINTER_ADDRESS`) only when `isDebugBuild() || user.isDev`;
  - printing to it returns `PrintOutcome.SaveToFile(taggedText)`, which `PrinterConnectorViewModel`
    hands to an SAF "Save As" picker (user-reachable in any build).
- **Result:**
  - the entry is always offered, renamed for users (e.g. "Nyomtatás fájlba");
  - a warning shows on Print Settings while it is selected, and on each print section using it;
  - the saved file is readable plain text.

## Behavioral requirements
- Remove the `isDebugBuild() || isDev` gate. Keep `isDev` if other features use it.
- Warning text (Hungarian, `InfoCard`/warning variant), e.g. "Fájlba nyomtatás van kiválasztva –
  a bizonylat nem kerül papírra." Show it on `PrintSettingsScreen` when selected, and inside
  `PrinterConnector` when it is the active printer.
- File content: **strip the Datecs formatting tags** from `taggedText` before saving, so users
  get readable text. Keep a debug-only option to save the raw tagged text if developers rely on
  it (check `DevPrintFileNameBuilder`/RN-migration Task 03b usage).
- The file name follows `DevPrintFileNameBuilder`; drop any "dev" wording from user-visible
  names.

## Testing requirements
- `BluetoothHelper` test: the entry is present in a release-like configuration.
- Tag-stripping unit test using the existing print builders' output.
- PrintSettings ViewModel: the warning flag follows the selection.

## Non-goals
PDF output (that's the server's invoice PDF, Task 17).

## Depends on
Nothing.

## References
`printer/BluetoothHelper.kt`, `printer/BorealPrinter.kt`, `ui/components/PrinterConnector*.kt`,
`ui/screens/PrintSettings*.kt`, `domain/utils/DevPrintFileNameBuilder*`;
`rn-migration-tasks/03b-development-print.md`.

## Status

✅ Done (App only).

**What was built**
- `BluetoothHelper.getPairedDevices()` always offers the file printer, named "Nyomtatás fájlba" (was
  "Fejlesztői teszt"). The `isDev` parameter and `isDebugBuild()` are gone; `PrintSettingsViewModel` no
  longer needs `UserRepository`. `isDev` stays for the error details elsewhere.
- New `WarningCard` (amber). "Fájlba nyomtatás van kiválasztva – a bizonylat nem kerül papírra." shows
  on Print Settings under the printer dropdown while the file printer is selected (also before saving),
  and at the top of `PrinterConnector`, so every print section shows it (sell, storage, stock list,
  settlement, end errand).
- New `domain/utils/PrintTextTags.strip()`: the saved file has no Datecs tags. Only the printer's own tags
  are removed (`b u i s w h`, `reset left center right`), so a name such as "{Kft}" survives.

**Differences from the spec**
- No raw-tags option for developers (decided with the user: nobody keeps it). Today the app only
  writes `{b}`/`{/b}`, so the raw file differed from the readable one by those markers alone.
- `DevPrintFileNameBuilder` and `DEV_PRINTER_ADDRESS` keep their names (internal); the generated file
  names never had "dev" wording.
- The tag test builds its text with the stock-list builder (the one with a short fixture) plus a literal
  with every tag, not all three builders.

**Manual guide (real device, a user without the dev flag, release or debug build)**
1. Print Settings: the printer list contains "Nyomtatás fájlba". Pick it: the amber warning appears under
   the dropdown. Pick a real printer: it disappears. (Do not save a real printer choice you do not want.)
2. Save with "Nyomtatás fájlba", open any print screen (a receipt, the stock list): the warning is at the top.
3. Connect, Print: the Android "Save As" picker opens with the suggested name. Save, open the file: plain
   text, the header without `{b}`, columns aligned. Cancel the picker: no error, no receipt marked printed.

**Verification:** ktlintCheck, detekt, unit tests, `assembleDebug`, `compileDebugAndroidTestKotlin` green.
New/changed unit tests: `PrintTextTagsTest` 4, `BluetoothHelperTest` 8, `PrintSettingsViewModelTest` 7,
`PrinterConnectorViewModelTest` 13, all passing. Emulator only: `PrinterConnectorContentTest` 9,
`PrintSettingsScreenTest` 4, `PrintSectionContentTest` 3, 0 failures. The manual guide is NOT run on a device.

**Fix found on a device:** the first version of the tag pattern had an unescaped `}`. The JVM accepts that,
Android's ICU regex engine does not, so printing to the file printer crashed with
`PatternSyntaxException` (the unit tests run on the JVM and could not see it). The braces are escaped now,
and `PrintTextTagsInstrumentedTest` runs the stripper on the emulator's own engine (seen failing with the old
pattern, passing with the fix).
