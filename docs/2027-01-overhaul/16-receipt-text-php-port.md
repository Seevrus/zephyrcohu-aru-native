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
