# Phase 3A — Financial correctness

## Implemented

- Saga transitions are persisted independently; the orchestration method no longer holds a database transaction open during remote HTTP calls.
- Added `DEBIT_PENDING`, `CREDIT_PENDING`, and `REVERSAL_PENDING` states to represent ambiguous remote outcomes.
- A successful compensation remains `REVERSED`; failure handling no longer overwrites it with `FAILED`.
- Ambiguous debit/credit HTTP outcomes are checked against ledger history before retry or compensation.
- A pending reversal can be retried using the ledger's idempotent reverse operation.
- Correlation IDs cannot be reused with a different sender, recipient, or amount.
- Monetary fields in the user, payment and ledger services now use `BigDecimal` and DECIMAL(19,2).
- Ledger writes are serialized per account using MySQL advisory locks. Debits enforce available balance while holding the account lock.
- Ledger debit replay validates the original amount; reversals require a matching original debit and amount.
- Added focused unit tests for ledger balance/idempotency/reversal validation and saga compensation/reconciliation behavior.

## Local validation

From the repository root:

```powershell
mvn clean verify
```

The test suites added in this phase run as part of Maven Verify.

## Database migration — required for existing installations

The previous model used floating-point columns. Before running this version against an existing database:

1. Stop the application containers.
2. Back up `userdb`, `paymentdb`, and `ledgerdb`.
3. Run the preflight queries in `securepay-source/mysql/migrations/phase-3a-decimal-migration.sql`.
4. Reconcile null or greater-than-two-decimal values; do not blindly round financial data.
5. Apply the ALTER statements in that script.
6. Start the stack and verify balances against a known ledger sample.

The SQL script is intentionally manual; it is not automatically executed by the MySQL init container, which only runs initialization scripts for a new data volume.

## Important limitations / follow-up

- MySQL named locks are database-specific and require MySQL 8 in this deployment.
- The saga is not a substitute for a durable workflow engine/outbox. Pending states must be monitored and retried; production should add a scheduled reconciliation worker and operational alerting.
- Unit tests do not prove multi-process concurrency behavior. Add MySQL-backed integration tests that run simultaneous debits against one account.
- External deposits still use a generated transaction ID and need a caller-supplied idempotency key plus a recoverable two-leg deposit workflow.
- Production security, credential rotation, schema migration automation, and a durable notification outbox remain separate work.
