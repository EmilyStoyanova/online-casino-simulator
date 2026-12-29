-- Read-only reconciliation of blackjack rounds with the wallet ledger from V17 on (docs/plans/blackjack.md §4.1,
-- docs/database.md "Blackjack rounds (V17)"). It checks what the database does not enforce: that every round's
-- ledger entries are its own (player, type, amount, reference, order), and that no blackjack ledger entry
-- exists without exactly one round. Outcome, stake and payout of a round are enforced by its CHECKs.
-- Run only within an approved rollout, after verify-migrations.sql reported V17:
--   infrastructure/neon/readonly-query.sh < infrastructure/neon/verify-blackjack.sql
-- readonly-query.sh wraps it in a READ ONLY transaction that is rolled back. Counts only: no row contents, and
-- never a shoe, are read. Valid with an empty table (every count 0). Comparisons are NULL-safe.
-- BlackjackServiceIT runs it on rounds played by BlackjackService and on deliberately inconsistent rows.

\conninfo

-- 1. Expected: 0 in every column.
--    missing_entries            an entry id of a round does not exist in the ledger
--    entries_of_another_player  an entry in another player's wallet
--    entries_with_wrong_type    not BLACKJACK_STAKE (bet, double down) or BLACKJACK_PAYOUT
--    entries_with_wrong_amount  bet or double down <> -bet, or payout <> total_payout
--    entries_with_wrong_reference  reference <> round id, or key <> blackjack-round:<id>:stake|double|payout
--    entries_out_of_order       the order is not bet, double down, payout
--    rounds_with_wrong_balance_after  balance_after <> balance_after of the round's last entry
--    blackjack_entries_not_in_exactly_one_round
WITH parts AS (
    SELECT id, user_id, 'stake' AS part, 'BLACKJACK_STAKE' AS type, -bet AS amount, stake_transaction_id AS entry_id
    FROM blackjack_rounds
    UNION ALL
    SELECT id, user_id, 'double', 'BLACKJACK_STAKE', -bet, double_transaction_id
    FROM blackjack_rounds WHERE double_transaction_id IS NOT NULL
    UNION ALL
    SELECT id, user_id, 'payout', 'BLACKJACK_PAYOUT', total_payout, payout_transaction_id
    FROM blackjack_rounds WHERE payout_transaction_id IS NOT NULL
),
entries AS (
    SELECT p.id, p.user_id, p.part, p.type, p.amount, t.id AS found_id, w.user_id AS owner, t.type AS found_type,
           t.amount AS found_amount, t.reference, t.idempotency_key
    FROM parts p
    LEFT JOIN wallet_transactions t ON t.id = p.entry_id
    LEFT JOIN wallets w ON w.id = t.wallet_id
)
SELECT
    (SELECT count(*) FROM entries WHERE found_id IS NULL) AS missing_entries,
    (SELECT count(*) FROM entries WHERE owner IS DISTINCT FROM user_id) AS entries_of_another_player,
    (SELECT count(*) FROM entries WHERE found_type IS DISTINCT FROM type) AS entries_with_wrong_type,
    (SELECT count(*) FROM entries WHERE found_amount IS DISTINCT FROM amount) AS entries_with_wrong_amount,
    (SELECT count(*) FROM entries
     WHERE reference IS DISTINCT FROM id::text OR idempotency_key IS DISTINCT FROM 'blackjack-round:' || id || ':' || part)
        AS entries_with_wrong_reference,
    (SELECT count(*) FROM blackjack_rounds
     WHERE double_transaction_id <= stake_transaction_id
        OR payout_transaction_id <= GREATEST(stake_transaction_id, double_transaction_id))
        AS entries_out_of_order,
    (SELECT count(*) FROM blackjack_rounds r
     LEFT JOIN wallet_transactions t ON t.id = GREATEST(r.stake_transaction_id, r.double_transaction_id, r.payout_transaction_id)
     WHERE r.balance_after IS DISTINCT FROM t.balance_after)
        AS rounds_with_wrong_balance_after,
    (SELECT count(*) FROM wallet_transactions t
     WHERE t.type IN ('BLACKJACK_STAKE', 'BLACKJACK_PAYOUT')
       AND (SELECT count(*) FROM blackjack_rounds r
            WHERE t.id IN (r.stake_transaction_id, r.double_transaction_id, r.payout_transaction_id)) <> 1)
        AS blackjack_entries_not_in_exactly_one_round;

-- 2. For the record. Expected: stake_entries = rounds + doubled_rounds and payout_entries = paid_rounds.
SELECT
    (SELECT count(*) FROM blackjack_rounds) AS rounds,
    (SELECT count(*) FROM blackjack_rounds WHERE status = 'PLAYER_TURN') AS open_rounds,
    (SELECT count(*) FROM blackjack_rounds WHERE double_transaction_id IS NOT NULL) AS doubled_rounds,
    (SELECT count(*) FROM blackjack_rounds WHERE total_payout > 0) AS paid_rounds,
    (SELECT count(*) FROM wallet_transactions WHERE type = 'BLACKJACK_STAKE') AS stake_entries,
    (SELECT count(*) FROM wallet_transactions WHERE type = 'BLACKJACK_PAYOUT') AS payout_entries;
