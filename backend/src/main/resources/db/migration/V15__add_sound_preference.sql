-- V15: sound effects setting (W6-5, docs/plans/week-06.md) in the existing user_preferences (V14). Off by
-- default: existing rows and users without a row keep silence until they switch it on.

ALTER TABLE user_preferences ADD COLUMN sound_enabled BOOLEAN NOT NULL DEFAULT FALSE;
