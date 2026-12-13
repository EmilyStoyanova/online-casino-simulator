-- V13: acceptance of the legal documents and self-service account deletion (docs/plans/legal-compliance.md).
--
-- - Which version of the Terms of Use a user accepted and of the Privacy Policy they acknowledged, and when.
--   Both pairs are set together (at registration or on the acceptance page) or not at all; existing rows stay
--   NULL, so every existing player must accept before using the protected features. Administrators are exempt
--   (application rule, as for email verification).
-- - Status DELETED: a deleted account keeps its row (wallets, ledger entries, rounds and quiz submissions
--   reference it with ON DELETE RESTRICT and are append-only), but its email, display name and password
--   are replaced and it can never sign in again. No existing row is changed.

ALTER TABLE users
    ADD COLUMN terms_version           VARCHAR(20),
    ADD COLUMN terms_accepted_at       TIMESTAMPTZ,
    ADD COLUMN privacy_version         VARCHAR(20),
    ADD COLUMN privacy_acknowledged_at TIMESTAMPTZ,
    ADD CONSTRAINT ck_users_terms   CHECK ((terms_version IS NULL) = (terms_accepted_at IS NULL)),
    ADD CONSTRAINT ck_users_privacy CHECK ((privacy_version IS NULL) = (privacy_acknowledged_at IS NULL)),
    DROP CONSTRAINT ck_users_status,
    ADD CONSTRAINT ck_users_status  CHECK (status IN ('ACTIVE', 'DISABLED', 'DELETED'));
