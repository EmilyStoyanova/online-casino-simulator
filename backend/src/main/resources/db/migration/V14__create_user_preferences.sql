-- V14: user preferences (W6-4, docs/plans/week-06.md). One row per user, created at the first change; a user
-- without a row has the defaults. Only the reduced-motion setting for now: SYSTEM follows the operating
-- system, ON always reduces motion, OFF never does. No existing row is changed.

CREATE TABLE user_preferences (
    user_id        UUID        PRIMARY KEY,
    reduced_motion VARCHAR(10) NOT NULL DEFAULT 'SYSTEM',
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT fk_user_preferences_user  FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    CONSTRAINT ck_user_preferences_motion CHECK (reduced_motion IN ('SYSTEM', 'ON', 'OFF'))
);
