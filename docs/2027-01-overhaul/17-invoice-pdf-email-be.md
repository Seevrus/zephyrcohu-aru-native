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
