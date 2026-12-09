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
