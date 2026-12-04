-- Phase 3B authentication and RBAC migration.
-- Back up userdb before applying. Legacy accounts retain CUSTOMER and NULL password_hash
-- until a verified activation/reset flow is implemented. Never assign shared passwords.
ALTER TABLE userdb.users
    ADD COLUMN password_hash VARCHAR(100) NULL,
    ADD COLUMN role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER';
-- Promote only an out-of-band verified administrator. No public admin registration exists.
-- UPDATE userdb.users SET role = 'ADMIN' WHERE email = 'verified-admin@example.com';
