# Task 17 · BE: invoice PDF, scheduled email delivery, storage and API (ZB-23)

**Repo:** BE · **Closes:** BE part of ZB-23 · **Size:** L

## Goal
For every receipt that has an email address, the server renders a PDF that looks like the
thermal printout, stores it, and emails it via scheduler-driven background work. Integra can
download, delete and bulk-delete the stored PDFs.

## Business context
ZB-23 requirements:
- The PDF is as close as possible to the thermal paper: A4 with proper margins, a line never
  split across pages, page numbers allowed, the same line width, font and size.
- No e-signature.
- The address it was sent to (or null) is stored.
- An API to download, delete and bulk-delete.

Hosting is plain cPanel with **no queue daemon**, only cron. Delivery is not immediate, and that
is accepted. **Approved dependency: `dompdf/dompdf`.**

## Starting / resulting state
- **Start:**
  - cron already runs the scheduler (`Kernel::schedule` has four daily commands);
  - `config/queue.php` defaults to the `database` driver, but there is no `jobs` or
    `failed_jobs` table;
  - Task 16 provides the receipt text.
- **Result:**
  - the database queue is set up and drained by the scheduler;
  - a `SendReceiptInvoice` job renders, stores and mails;
  - `receipts` gains the email and PDF fields;
  - the PDF endpoints exist.

## Data requirements
- Migrations: the Laravel `jobs` and `failed_jobs` tables (`php artisan make:queue-table`,
  `make:queue-failed-table`; check with `search-docs` for Laravel 13).
- `receipts`:
  - `email` (nullable; the address requested by the App);
  - `email_sent_to` (nullable; set when actually sent);
  - `email_sent_at` (nullable);
  - `pdf_path` (nullable).
- Storage: the `local` (private) disk at `invoices/{company_id}/{year}/{receipt_id}.pdf`.

## Behavioral requirements
- **Queue on cron (established pattern for shared hosting):** in `Kernel::schedule`,
  `$schedule->command('queue:work --stop-when-empty --tries=3 --max-time=50')->everyMinute()
  ->withoutOverlapping()`.
  - Set `QUEUE_CONNECTION=database` in production `.env` (record it in deployment notes for the
    user, no secrets).
  - Verify the `withoutOverlapping` lock expiry and the cache store with `search-docs`
    "scheduling".
- **Dispatch:** in `create_receipts`, for each receipt with a non-empty `email`, dispatch
  `SendReceiptInvoice` with `->afterCommit()`. Task 05 made the request transactional, so a
  rolled-back receipt never mails.
- **Job:**
  1. Build the text (Task 16) and strip or map the Datecs tags.
  2. Render the PDF with dompdf: monospace font (DejaVu Sans Mono, bundled), fixed font size
     chosen so 67 columns fit the A4 content width with margins, and a **fixed number of lines
     per page**. Paginate the text yourself and emit explicit page breaks, so no line is ever
     split. Add a page number footer ("n / N").
  3. Store it and set `pdf_path`.
  4. Mail the PDF as an attachment via a `ReceiptInvoice` Mailable (Hungarian subject and body,
     sender from config), then set `email_sent_to` and `email_sent_at`.

  The job is idempotent: skip the steps already done. Failures retry up to 3 times, then land in
  `failed_jobs`.
- **Storno receipts:** mail the storno to the original receipt's address too, if it had one.
  Confirm with the user; default yes.
- **Startup scope:** only receipts created after deployment. No backfill.

## API requirements
Ability `I` (Integra), company-scoped:
- `GET receipts/{id}/pdf` → the PDF (`application/pdf`). If missing but the receipt exists,
  render on demand (synchronously) and store it.
- `DELETE receipts/{id}/pdf` → deletes the file and nulls `pdf_path`.
- `POST receipts/pdf/delete` with `{ "data": { "ids": [..] | "*" } }` → bulk delete, returning
  the count (the same request shape as Task 23).
- `ReceiptResource` (Integra view) exposes `email`, `emailSentTo`, `emailSentAt`, `hasPdf`.

## Testing requirements
Pest:
- dispatch happens after commit only (`Queue::fake`, rollback case);
- the job renders, stores (`Storage::fake`) and mails (`Mail::fake` + `assertSent` with an
  attachment);
- idempotency on re-run;
- retry and failed handling;
- pagination: a fixture long enough for 3 pages → each page's line count ≤ the limit, no line
  split (assert on the text pages before rendering);
- endpoints: download (stored and on-demand), delete, bulk delete including `*`, cross-company →
  404;
- the scheduler entry exists (`schedule:list` assertion or a unit test over `Kernel`).

## Non-goals
The App email field (Task 18). E-signature.

## Depends on
Tasks 05 and 16.

## References
`app/Console/Kernel.php`, `config/queue.php`, `app/Http/Controllers/ReceiptController.php`,
`app/Mail/*`; the `laravel-best-practices` skill (mail, scheduling, queue rules).

## Manual test guide

In the BE repo. The App has no email field until Task 18, so an address is set by hand.

1. `php artisan migrate`.
2. Give a receipt an address and queue it (use your own address; `.env` sends by SMTP):
   ```
   php artisan tinker --execute '$r = App\Models\Receipt::latest("id")->first(); $r->forceFill(["email" => "you@example.com"])->save(); App\Jobs\SendReceiptInvoice::dispatch($r, App\Enums\ReceiptDocument::Invoice);'
   ```
3. `php artisan queue:work --stop-when-empty`. Expect the mail with the PDF, the file under
   `storage/app/private/invoices/`, and `email_sent_to` / `email_sent_at` on the row.
4. Compare the PDF with the printout of the same receipt. Try one long enough for two pages.
5. Cancel that receipt on the phone, run the worker again: the storno arrives as a second mail.
6. In Postman (Integra token): download both PDFs, delete them, download again (rendered anew),
   then the bulk delete.

## Deployment notes

- `composer install` (new: `dompdf/dompdf`), `php artisan migrate` (`jobs`, `failed_jobs`, seven
  columns on `receipts`).
- `QUEUE_CONNECTION` must be `database` (the default) or unset, not `sync`.
- Cron has to run `php artisan schedule:run` **every minute**.
- `MAIL_FROM_ADDRESS` / `MAIL_FROM_NAME` are the sender of the invoices.
- A mail that failed three times is in `failed_jobs`; `php artisan queue:retry all` sends it again.

## Status

Done (2026-12-14), not yet checked by the user.

**Built**
- `App\Jobs\SendReceiptInvoice(receipt, document)`: 3 tries (after 1 and 5 minutes), skips what
  is already sent, dropped if the receipt is gone. Queued after commit by `create_receipts` (new
  `data.*.email`, `nullable|string|email|max:255`) and by the first cancel of a receipt with an
  address.
- `App\Mail\ReceiptInvoice`, views `emails/receiptInvoice(-text)`, attachments
  `szamla-{n}-{yy}.pdf` / `sztorno-{n}-{yy}.pdf`.
- `App\Services\Receipts\`: `ReceiptPaginator` (62 lines, breaks after a separator or blank
  line), `ReceiptPdfRenderer` (A4, DejaVu Sans Mono 9 pt, 67 columns centred, "n / N"),
  `ReceiptPdfStore`. Files: `invoices/{company}/{year}/{receipt}[-storno].pdf` on the private disk.
- `receipts`: `email`, `email_sent_to`, `email_sent_at`, `pdf_path`, `storno_email_sent_to`,
  `storno_email_sent_at`, `storno_pdf_path`.
- API (ability `I`): `GET receipts/{id}/pdf`, `GET receipts/{id}/storno-pdf`,
  `DELETE receipts/{id}/pdf` (204, both files), `POST receipts/pdf/delete` →
  `{data:{deleted}}`. `ReceiptResource` adds `email`, `emailSentTo`, `emailSentAt`, `hasPdf`,
  `stornoEmailSentTo`, `stornoEmailSentAt`, `hasStornoPdf`. Deleting a receipt removes its files.
- Scheduler: `queue:work` every minute, overlap lock of 5 minutes.

**Differs from the text above**
- The storno is a document of its own (user decision): own columns and endpoint.
- The 67 columns do not fill the A4 width (user decision): the PDF should look like the slip.
- The print text has no Datecs tags, so there was nothing to strip.

**Seen, not changed**
- The printed storno number carries the invoice's year code, not `cancel_year_code` (same in the
  App), so a storno made in the next year would show the old year. The PDF and mail follow the print.
- Sending does not reset `last_downloaded_at`: Integra sees the sent-at fields only on a full query.

**Verified**: 343 Pest tests passed, Pint, `composer validate`; two sample PDFs looked at.
Manual test (user, 2026-12-14): the mail arrived and the PDF looks right.

### Follow-up (2026-12-19): new mail body, company phone and email required
- The mail body follows the user's template: greeting "Tisztelt Cím!", the attachment sentence, then issuer
  (`vendor_name`), recipient (`buyer_name`), gross total as `50800.00 HUF` (storno negative), payment deadline
  (`paid_date`, `2026.12.24`), the company phone to call, and the no-reply line. HTML and text views both.
- The storno uses the same template; its first sentence names the invoice it cancels (my wording, not from the
  template). The invoice serial number is only in the subject now, as the template says.
- `companies.phone_number` and `companies.email` are NOT NULL (migration `make_company_phone_number_and_email_required`,
  fails if a company still lacks one; checked: none in the dev DB). Check production before deploying.
- Tests: `DeliveryTest` has a new test for the body and the storno assertions follow the new format.
  The shared receipt-text fixtures (BE and App copies, manifest rewritten) no longer have a null company phone:
  all use `+36201112233`; `no-delivery` now has an agent phone (so its golden text gained that number), leaving
  `private-person` as the one case that prints the company phone. The App's `Company.phoneNumber` stays nullable
  on purpose: the unauthenticated company list maps a `PartialCompany` (id and name only) into it.
- Verified: 394 Pest tests passed, Pint. Not seen: the mail rendered in a real mail client.
