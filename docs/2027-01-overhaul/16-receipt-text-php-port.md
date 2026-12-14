# Task 16 · BE: PHP port of the receipt print text, with shared golden fixtures (ZB-23)

**Repo:** BE (+ fixtures copied into App tests) · **Closes:** part of ZB-23 · **Size:** M

## Goal
The server can produce, from its own stored receipt data, exactly the text the phone prints for
that receipt. This text is the content of the PDF invoice (Task 17).

## Business context
ZB-23: the PDF must look as much like the thermal printout as possible (same line width, font
and size). Review decision: **port `PrintReceiptTextBuilder` to PHP**, accepting two
implementations, because changes are rare (the first in a year). The two must be kept in sync
by tests.

## Starting / resulting state
- **Start:** only the Kotlin builder exists (`PrintReceiptTextBuilder`, ≈ 400 lines, plus
  `TextPadding`), after Tasks 14–15 simplified it.
- **Result:**
  - a PHP builder (e.g. `App\Services\Receipts\ReceiptTextBuilder`) producing plain text;
  - a set of **golden fixtures** (receipt JSON → expected text) that both test suites assert
    against.

## Data requirements
- The builder reads from the `Receipt` model and its relations (items, other items, VAT
  amounts, vendor and buyer fields). Anything the Kotlin builder takes from elsewhere (company
  data, the partner, the printer configuration) must be available server-side. List those inputs
  first and confirm each has a server-side source. If one is missing (e.g. a display field held
  only on the phone), add it to the receipt payload and column, or raise it with the user.
- **Fixtures:**
  - `tests/Fixtures/receipt-text/*.json` + `*.txt` in the BE;
  - **identical copies** in the App at `app/src/test/resources/receipt-text/`.
  - Cover at least:
    - cash and transfer payment;
    - discounts;
    - other items;
    - multiple VAT rates;
    - storno;
    - a private-person buyer without a VAT number;
    - delivery address;
    - long names (truncation);
    - non-ASCII Hungarian characters.
- **Datecs formatting tags** (bold, size and so on) in the Kotlin output: the PHP builder emits
  the same tagged text, and a separate step strips or maps the tags for the PDF (Task 17). That
  keeps the fixtures byte-identical across languages.

## Behavioral requirements
- The same padding, truncation, number formatting (Hungarian thousands separator, integer
  forints) and multibyte handling as Kotlin. Use `mb_*` functions, never byte-based ones.
- A KDoc on the Kotlin builder and a PHPDoc on the PHP builder both state: "Mirrored in
  <other repo path>; any change must update both and the shared fixtures."

## Testing requirements
- Pest: every fixture JSON → the builder → equals its `.txt` byte for byte.
- App: a new unit test runs the same fixtures through the Kotlin builder (the fixture JSON maps
  to the builder's domain inputs).
- A fixture-sync check: a Pest test fails if the BE fixture directory's file hashes differ from
  a committed manifest. The App test reads the same manifest. This is the cheapest drift alarm
  across two repos.

## Non-goals
PDF rendering, email, API (Task 17).

## Depends on
Task 15.

## References
`app/src/main/java/com/zephyr/boreal/domain/utils/PrintReceiptTextBuilder.kt`, `TextPadding.kt`,
`app/src/test/.../PrintReceiptTextBuilderTest.kt`; BE `app/Models/Receipt.php` and relations.

## Manual test guide

Restart the local backend first, so it picks up the `intl` extension.

1. Sell to a cash partner, with at least one discounted line and two items whose names start with
   accented letters. Print. The discounted line now has its `Megjegyzés:` line, and the payment line
   says `Készpénz` with the rounding line below the VAT totals.
2. Sell to a transfer partner and print: `Átutalás`, no rounding amount.
3. Cancel one of them and print the storno: `STORNO SZÁMLA`, negated amounts, `(visszajáró)`.
4. Optional, the server's text of the last receipt (it should read like the printout):
   `php artisan tinker --execute 'echo (new App\Services\Receipts\ReceiptTextBuilder)->build(App\Models\Receipt::latest("id")->first(), false);'`

## Status

Done (2026-12-14). The user checked the PHP builder's output: as expected.

**Built**
- BE: `App\Services\Receipts\ReceiptTextBuilder::build(Receipt $receipt, bool $isCancel): string`. It
  reads the `company`, `items`, `otherItems` and `vatAmounts` relations. `ext-intl` is now required in
  `composer.json`.
- App: `PrintReceiptTextBuilder.build(isCancel, user, receipt)`. The `partner` parameter is gone: payment
  method and rounding line come from the receipt's own dates.
- Fixtures: `tests/Fixtures/receipt-text/` (BE) and `app/src/test/resources/receipt-text/` (App), with
  `manifest.json` (SHA-256) and `ordering.json`. Line endings pinned to LF in both `.gitattributes`.
  To change a text: change both builders, copy the files to both repos, rewrite the manifest.

**Differences from the spec above**
- The receipt text has no thousands separators and no Datecs formatting tags, so Task 17 has no tags to
  strip.
- Item order: the JVM's collator differs from ICU for some names (`Megye`/`Meggy`, names with spaces).
  The `.txt` fixtures avoid those; `ReceiptItemOrderTest` (instrumented) checks `ordering.json` on
  Android, and Pest checks it in PHP (ICU 77.1, as on the server).

**Bugs fixed on the way**
- BE dropped every `discountName` (not fillable on `ReceiptItem`), so discounted lines printed without
  their note. Receipts stored before this have no note.
- App could not read a created receipt when the seller had no phone number.

**Seen, not changed**
- A partner with a central address and no delivery location: the App sends empty delivery fields, which
  `create_receipts` rejects (422).

**Verified**: BE 297 tests; App 690 unit tests, detekt, ktlint; `ReceiptItemOrderTest` on emulator-5554.
