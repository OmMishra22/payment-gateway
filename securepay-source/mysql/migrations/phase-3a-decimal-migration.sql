-- SecurePay Core Phase 3A: convert persisted monetary values to exact decimal types.
-- BACK UP all four databases before running this script.
-- Run against the same MySQL instance used by the Compose stack.
-- Preflight: these queries must return zero before applying NOT NULL conversions.

SELECT COUNT(*) AS null_user_balances FROM userdb.users WHERE balance IS NULL;
SELECT COUNT(*) AS null_payment_amounts FROM paymentdb.transactions WHERE amount IS NULL;
SELECT COUNT(*) AS null_ledger_amounts FROM ledgerdb.ledger_entries WHERE amount IS NULL;

-- Review any rows with more than two fractional digits before conversion.
-- Do not silently round financial records; reconcile them before proceeding.
SELECT id, balance FROM userdb.users
WHERE balance IS NOT NULL AND balance <> ROUND(balance, 2);
SELECT id, amount FROM paymentdb.transactions
WHERE amount IS NOT NULL AND amount <> ROUND(amount, 2);
SELECT id, amount FROM ledgerdb.ledger_entries
WHERE amount IS NOT NULL AND amount <> ROUND(amount, 2);

-- Apply only after the preflight checks and reconciliation are complete.
ALTER TABLE userdb.users
    MODIFY COLUMN balance DECIMAL(19, 2) NOT NULL DEFAULT 0.00;

ALTER TABLE paymentdb.transactions
    MODIFY COLUMN amount DECIMAL(19, 2) NOT NULL;

ALTER TABLE ledgerdb.ledger_entries
    MODIFY COLUMN amount DECIMAL(19, 2) NOT NULL;
