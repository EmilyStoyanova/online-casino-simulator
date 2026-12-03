-- Round history of a player (docs/plans/week-06.md, W6-1; GET /api/v1/games/roulette/history).
--
-- The history reads one player's rounds, newest first, in keyset pages:
--   WHERE user_id = ? [AND stake_transaction_id < ?] ORDER BY stake_transaction_id DESC LIMIT n
-- stake_transaction_id is the order key: it is unique (uq_roulette_rounds_stake_entry), and a round's
-- stake entry is written while the player's wallet is locked, so ledger ids grow in the order in which
-- one player's rounds were played. The round id is a random UUID and created_at comes from the
-- application clock, so neither gives a reliable order.
--
-- The existing indexes do not serve this query: uq_roulette_rounds_request (user_id, request_id) would
-- need a sort of all the player's rounds, and uq_roulette_rounds_stake_entry has no user_id prefix.
--
-- An index only: no data changes. Builds without this migration ignore it (Flyway's default for
-- future migrations).
CREATE INDEX ix_roulette_rounds_user_id_stake_transaction_id
    ON roulette_rounds (user_id, stake_transaction_id DESC);
