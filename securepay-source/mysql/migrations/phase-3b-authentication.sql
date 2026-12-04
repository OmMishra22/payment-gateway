-- Phase 3B authentication and RBAC migration.
-- Back up userdb before applying. These statements are idempotent even if
-- Hibernate ddl-auto:update has already created one or both columns.
-- Legacy accounts retain CUSTOMER and NULL password_hash until verified
-- account activation/reset is implemented. Never assign shared passwords.

SET @has_password_hash = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema='userdb' AND table_name='users' AND column_name='password_hash'
);
SET @ddl_password_hash = IF(@has_password_hash=0,
  'ALTER TABLE userdb.users ADD COLUMN password_hash VARCHAR(100) NULL',
  'SELECT ''password_hash already exists''');
PREPARE phase3b_stmt FROM @ddl_password_hash;
EXECUTE phase3b_stmt;
DEALLOCATE PREPARE phase3b_stmt;

SET @has_role = (
  SELECT COUNT(*) FROM information_schema.columns
  WHERE table_schema='userdb' AND table_name='users' AND column_name='role'
);
SET @ddl_role = IF(@has_role=0,
  'ALTER TABLE userdb.users ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT ''CUSTOMER''',
  'SELECT ''role already exists''');
PREPARE phase3b_stmt FROM @ddl_role;
EXECUTE phase3b_stmt;
DEALLOCATE PREPARE phase3b_stmt;

-- Promote only an out-of-band verified administrator. No public admin registration exists.
-- UPDATE userdb.users SET role = 'ADMIN' WHERE email = 'verified-admin@example.com';
