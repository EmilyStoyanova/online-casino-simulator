-- V11: Email verification (auth module; docs/database.md, "Email verification (V11)").
--
-- - `users.email_verified_at`: when the address was verified. Accounts created by the registration
--   flow are verified at creation (the account only exists after its address proved control). Existing
--   rows stay NULL: existing players verify at their next sign-in, the bootstrap administrator is
--   exempt (application rule). No existing row is changed by this migration.
-- - `email_verification_tokens`: the SHA-256 hashes of emailed tokens, never a token. Insert-only
--   until consumed; using one token consumes every active token of the same address and purpose.
-- - `email_outbox`: emails to send (transactional outbox, at-least-once). A worker claims one row at a
--   time with a lease (`lease_token`, `lease_expires_at`); every later update checks the lease token.
--   The token of a link is created by the worker at sending time, so no plaintext token is stored.
ALTER TABLE users ADD COLUMN email_verified_at TIMESTAMPTZ;

CREATE TABLE email_verification_tokens (
    id          UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    purpose     VARCHAR(20)  NOT NULL,
    -- The address the link was sent to (normalised); for VERIFICATION it must still be the account's.
    email       VARCHAR(254) NOT NULL,
    user_id     UUID         REFERENCES users (id) ON DELETE CASCADE,
    -- The delivery attempt that created the token (no foreign key: sent outbox rows are deleted first).
    outbox_id   UUID         NOT NULL,
    token_hash  BYTEA        NOT NULL,
    created_at  TIMESTAMPTZ  NOT NULL,
    expires_at  TIMESTAMPTZ  NOT NULL,
    consumed_at TIMESTAMPTZ,
    CONSTRAINT uq_email_verification_tokens_hash        UNIQUE (token_hash),
    CONSTRAINT ck_email_verification_tokens_purpose     CHECK (purpose IN ('REGISTRATION', 'VERIFICATION')),
    CONSTRAINT ck_email_verification_tokens_email       CHECK (email = lower(btrim(email))),
    -- A registration has no account yet; a verification always belongs to one.
    CONSTRAINT ck_email_verification_tokens_user        CHECK ((purpose = 'VERIFICATION') = (user_id IS NOT NULL)),
    CONSTRAINT ck_email_verification_tokens_hash_length CHECK (octet_length(token_hash) = 32),
    CONSTRAINT ck_email_verification_tokens_expiry      CHECK (expires_at > created_at),
    CONSTRAINT ck_email_verification_tokens_consumed    CHECK (consumed_at IS NULL OR consumed_at >= created_at)
);

-- Active tokens of an address (capacity check, consuming the siblings of a used token).
CREATE INDEX ix_email_verification_tokens_email_active ON email_verification_tokens (email, purpose)
    WHERE consumed_at IS NULL;
-- Cleanup of expired tokens (hourly job).
CREATE INDEX ix_email_verification_tokens_expires_at ON email_verification_tokens (expires_at);

CREATE TABLE email_outbox (
    id                  UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    kind                VARCHAR(20)  NOT NULL,
    -- Recipient: the address for a registration link (no account yet), the account otherwise; the
    -- account's current address is read when the email is sent.
    email               VARCHAR(254),
    user_id             UUID         REFERENCES users (id) ON DELETE CASCADE,
    language            VARCHAR(2)   NOT NULL,
    state               VARCHAR(10)  NOT NULL DEFAULT 'PENDING',
    attempts            INTEGER      NOT NULL DEFAULT 0,
    next_attempt_at     TIMESTAMPTZ  NOT NULL,
    lease_token         UUID,
    lease_expires_at    TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL,
    completed_at        TIMESTAMPTZ,
    provider_message_id VARCHAR(200),
    -- A code only (e.g. HTTP_429), never a message, address or token.
    failure_code        VARCHAR(40),
    CONSTRAINT ck_email_outbox_kind      CHECK (kind IN ('REGISTRATION_LINK', 'VERIFICATION_LINK', 'ACCOUNT_EXISTS')),
    CONSTRAINT ck_email_outbox_recipient CHECK (
        (kind = 'REGISTRATION_LINK' AND email IS NOT NULL AND user_id IS NULL)
        OR (kind <> 'REGISTRATION_LINK' AND email IS NULL AND user_id IS NOT NULL)),
    CONSTRAINT ck_email_outbox_email     CHECK (email IS NULL OR email = lower(btrim(email))),
    CONSTRAINT ck_email_outbox_language  CHECK (language IN ('en', 'bg')),
    CONSTRAINT ck_email_outbox_state     CHECK (state IN ('PENDING', 'SENT', 'SKIPPED', 'FAILED')),
    CONSTRAINT ck_email_outbox_attempts  CHECK (attempts >= 0),
    -- A lease is both fields or neither, and only a pending row can be leased.
    CONSTRAINT ck_email_outbox_lease     CHECK ((lease_token IS NULL) = (lease_expires_at IS NULL)
                                                AND (lease_token IS NULL OR state = 'PENDING')),
    -- Finished rows have a completion time, pending ones do not.
    CONSTRAINT ck_email_outbox_completed CHECK ((state = 'PENDING') = (completed_at IS NULL)),
    CONSTRAINT ck_email_outbox_sent      CHECK (provider_message_id IS NULL OR state = 'SENT')
);

-- At most one pending email of each kind per recipient: repeated requests do not queue duplicates.
CREATE UNIQUE INDEX uq_email_outbox_pending ON email_outbox (kind, (COALESCE(user_id::text, email)))
    WHERE state = 'PENDING';
-- The worker's queue.
CREATE INDEX ix_email_outbox_due ON email_outbox (next_attempt_at) WHERE state = 'PENDING';
-- Cleanup of finished rows (hourly job).
CREATE INDEX ix_email_outbox_completed_at ON email_outbox (completed_at) WHERE state <> 'PENDING';
