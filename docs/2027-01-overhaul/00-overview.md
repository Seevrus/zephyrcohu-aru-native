# Boreal ZB-20…ZB-32: Task Backlog

This directory turns the Jira project **ZB** (boreal.atlassian.net, issues ZB-20…ZB-32, written
in Hungarian) into deliverable tasks across both repos:

- **BE**: the Laravel backend at `d:\zephyrcohu-aru`;
- **App**: the native Android app at `d:\zephyrcohu-aru-native`.

Several tasks also change the contract with **Integra**, the external ERP that calls the
`I`/`AM` endpoints. The user coordinates that rollout: the new API version and the new App are
released once Integra is ready. Tasks therefore just implement the new contract.

Each task is a **deliverable increment**: it starts from building, runnable apps and leaves them
that way. The tasks are ordered so that dependencies come first.

## How to use a task file

1. Take the lowest-numbered task whose status is ⬜ and whose dependencies are ✅.
2. Read it, the design doc it references (if any), and the code paths it lists. Then enter plan
   mode and produce an implementation plan.
3. Implement it, run the verification listed below, and append a `## Status` section to the task
   file describing what was actually built (names, shapes, deviations). Later tasks rely on
   these notes, as in `rn-migration-tasks`.
4. Update the status table below. Jira is administered by the user: don't transition or edit ZB
   issues.

Task files follow the template **Goal · Business context · Starting / resulting state · Data
requirements · Behavioral requirements · API requirements · UI/UX notes · Testing requirements ·
Non-goals · Depends on · References**, with the repo(s) and ZB ticket(s) in the header line.

## Design documents

- [design-stock-transactions.md](design-stock-transactions.md): the rationale and data findings
  behind Tasks 01 and 03–07, and the ledger used by Task 19.
- [design-auth-device-activation.md](design-auth-device-activation.md): the design behind
  Tasks 08–12.
- [appendix-sql.md](appendix-sql.md): one-off SQL to run by hand at deployment.

The task files are authoritative where the two disagree (they carry the later decisions).

## Backlog

| # | Task | Repo | ZB | Depends on | Status |
|---|------|------|----|-----------|--------|
| 01 | Store-details freshness after loading | App | 31 | — | ✅ |
| 02 | "Á/K" column uses the payment method | App | bug | — | ✅ |
| 03 | Stock foundation: unique pivot, ledger, `StockService` | BE | 21 | — | ✅ |
| 04 | Strict, transactional loading endpoints | BE | 21 | 03 | ✅ |
| 05 | Transactional receipts, storno, round lifecycle | BE | (21/24/25) | 03 | ✅ |
| 06 | Strict loading logic (clamp, 409, idempotency, visibility) | App | 21 | 01, 04 | ✅ |
| 07 | Loading item selection as article tiles | App | 21 | 06 | ✅ |
| 08 | Device activation | BE | 20 | — | ✅ |
| 09 | Device unlock, sessions, step-up; retire app passwords | BE | 20 | 08 | ✅ |
| 10 | Device key, activation & PIN/pattern setup | App | 20 | 08, 09 | ✅ |
| 11 | Unlock, sessions, removing password login & round-end logout | App | 20 | 10 | ✅ |
| 12 | Step-up before round start and load start | App | 20 | 11 | ✅ |
| 13 | Partner type, private persons, active flag | BE | 26, 28 | — | ✅ |
| 14 | Private-person partners & active filtering | App | 26, 28 | 13 | ✅ |
| 15 | Every invoice electronic; simplified printing | BE + App | 23 | 02, 14 | ✅ |
| 15-2 | Readers of the same cached data share one request | App | bug | — | ✅ |
| 16 | PHP port of the receipt print text + golden fixtures | BE (+App tests) | 23 | 15 | ✅ |
| 17 | Invoice PDF, scheduled email, storage & API | BE | 23 | 05, 16 | ✅ |
| 18 | Customer email on the final sell screen | App | 23 | 15, 17 | ✅ |
| 19 | Stock list: "where is my store at today" | BE + App | 25 | 03, 05, 11 | ✅ |
| 20 | Round settlement list, any time and per day | BE + App | 24 | 02, 11 | ✅ |
| 20-2 | The settlement list on screen, before and without printing | App | 24 follow-up | 20 | ✅ |
| 21 | User-controlled barcode capture | App | 22 | — | ⬜ |
| 22 | Retire "last 10 rounds" history | App + BE | 27 | 19, 20 | ✅ |
| 23 | Bulk delete of partner lists | BE | 29 | — | ⬜ |
| 24 | Scope user deletion to the sender's company | BE | bug | — | ⬜ |
| 25 | File printer available to everyone | App | 30 | — | ⬜ |
| 26 | Back / forward / main-menu buttons | App | 32 | ideally last | ⬜ |
| 27 | A sale is booked exactly once (idempotent resend) | BE + App | bug | 05 | ⬜ |
| 28 | Cancelling a sale keeps the round's receipts | App | bug | — | ✅ |
| 29 | Loading review looks like the sell review | App | 21 follow-up | 07 | ⬜ |
| 30 | Sell screen stock survives an app restart | App | bug | — | ✅ |

**Suggested order:**

- Phase 0: 01, 02.
- Phase 1, stock integrity: 03 → 04 ∥ 05 → 06 → 07; 27 after 05.
- Phase 2, auth: 08 → 09 → 10 → 11 → 12.
- Phase 3, partners: 13 → 14.
- Phase 4, e-invoice: 15 → 16 → 17 → 18.
- Phase 5, reporting: 19 ∥ 20 → 22.
- Last: 26.

Tasks 15-2, 21, 23, 24, 25 and 30 are independent fillers, usable at any point.

**ZB → tasks:**

| ZB | Tasks |
|----|-------|
| 20 | 08–12 |
| 21 | 03, 04, 06, 07 |
| 22 | 21 |
| 23 | 15–18 |
| 24 | 20 |
| 25 | 19 |
| 26 | 13, 14 |
| 27 | 22 |
| 28 | 13, 14 |
| 29 | 23 |
| 30 | 25 |
| 31 | 01 |
| 32 | 26 |

## Ground rules (all tasks)

- **The system is not in use** (off season). There are no cutovers and no backward compatibility:
  old logic is removed, not kept alongside the new. Backfills, data resets and breaking schema
  changes are acceptable. BE and App changes of a feature ship together.
- **BE hosting is plain cPanel.** There is no queue daemon; cron runs the Laravel scheduler.
  Background work is scheduler-driven (Task 17 sets up the database queue drained by
  `queue:work --stop-when-empty` every minute).
- **BE conventions:**
  - follow `d:\zephyrcohu-aru\CLAUDE.md`: Pest feature tests (the test DB is MariaDB), run
    `vendor/bin/pint --dirty --format agent`, `php artisan make:*` with `--no-interaction`,
    `search-docs` before version-specific Laravel APIs;
  - read the `laravel-best-practices` skill rules for the concerns touched;
  - follow framework best practice and don't invent patterns;
  - the controllers' `catch (Exception) → BadRequestException` filter must let new domain
    exceptions through.
- **Approved additions:** the `app/Services` and `app/Enums` folders; the `dompdf/dompdf`
  Composer package (Task 17); the `androidx.camera:camera-mlkit-vision` artifact (Task 21). Any
  other new dependency or base folder still needs approval.
- **App conventions:** the "Shared conventions" section of `rn-migration-tasks/00-overview.md`
  applies unchanged:
  - MVVM + Hilt, the Boreal design system, Hungarian strings in `strings.xml`;
  - ViewModel state discipline;
  - the persistence durability classes: state cache vs record for every table or store you
    touch, and write real migrations for records;
  - offline-first;
  - `ktlintFormat`/`detekt`/`test`;
  - **instrumented tests only with a single device connected**.

## Decision log

| Date | Decision |
|------|----------|
| 2026-12-07 | Auth: approval in Integra (sync), user-chosen app-own PIN or pattern, server-verified, 24 h tokens refreshed by device-key signature, local-first unlock with background server confirmation, 24 h offline grace. Integra keeps passwords (no rotation, longer allowed). |
| 2026-12-07 | E-invoice: drop invoice type and copies; always "Eredeti"; PHP port of the print text with shared fixtures; email via the scheduler-drained queue. |
| 2026-12-07 | Receipts are never rejected on stock grounds; below-zero sales are applied and flagged. No CHECK constraint. |
| 2026-12-07 | `expiration_store` export: 0 duplicate pairs, 80 negative rows (76 in a likely primary store). |
| 2026-12-08 | Loading rule (Integra): no BE-side transfer, Integra books the primary. For each touched line, neither the primary nor the driver's store may end below `min(0, load-start qty)`. Existing negatives need no cleanup. |
| 2026-12-08 | Bulk delete only for partner lists. |
| 2026-12-08 | Settlement list should work offline: sync the day's rounds at round start and finish; the current round is local. |
| 2026-12-08 | Approved: `dompdf`, `camera-mlkit-vision`, `app/Enums`. Integra rollout timing is the user's concern. |
| 2026-12-11 | A phone session and an office session run side by side; the sign-in method decides the token's abilities (phone `A`, `L1`, `L2`, `NP`; password `I`, `AM`). |
| 2026-12-11 | Activation code: the approver chooses email or on-screen (shown once, only the hash stored). If email can't be done, the code is shown; a missing address is not an error. |
| 2026-12-12 | Task 09: passwords follow NIST SP 800-63B (16–64 characters, no composition rules, no expiry); a user without an `I`/`AM` role gets the same 401 as an unknown user on password login; nonces and step-up grants live in the file cache. |
| 2026-12-12 | Task 10: after activation the BE sets `last_active` (the App cannot parse a null); the activation record is kept out of Auto Backup; until Task 11 an ended session means activating again. |
| 2026-12-13 | Wrong PIN/pattern: growing waits (30 s from the 5th, then 1, 5 and 15 min), and the admin lock only at the 20th wrong entry the server sees. Offline grace stays 24 h. A role change ends the phone's token. |

**Defaults set by the planner** (overrule if needed):
- activation request TTL 10 min; 20 wrong entries → device lock (waits from the 5th);
- idle re-lock after 15 min in the background;
- PIN at least 6 digits; pattern at least 5 dots;
- Integra passwords 12–64 characters;
- ledger retention 13 months;
- storno invoices emailed to the original address.
