# Appendix: one-off SQL

Statements that are run by hand, once per database. A local database filled by `db:seed` needs
none of them: the seeder writes the same rows.

## Opening balances of the stock ledger (Task 03)

Run after `php artisan migrate`, with Tasks 04–05 already in place: until then, stock changes
bypass the ledger.

It records the current quantity of every non-zero stock row, negative ones included. Rows that
already have a movement are skipped, so running it again does no harm. Negative opening balances
are not flagged: `is_negative_flagged` marks movements that should not have happened.

```sql
INSERT INTO stock_movements
    (company_id, store_id, expiration_id, `change`, quantity_after, reason, created_at)
SELECT s.company_id, es.store_id, es.expiration_id, es.quantity, es.quantity, 'opening_balance', NOW()
FROM expiration_store es
JOIN stores s ON s.id = es.store_id
WHERE es.quantity <> 0
  AND NOT EXISTS (
      SELECT 1
      FROM stock_movements m
      WHERE m.store_id = es.store_id
        AND m.expiration_id = es.expiration_id
  );
```
