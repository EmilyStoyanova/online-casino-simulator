-- V16: free balance restore (implementation plan v1.1, Week 7-8; docs/user-scenarios.md S5): the credit type
-- BALANCE_RESTORE, at most one entry per wallet and UTC day (idempotency key "balance-restore:<date>").
-- Replaces the V12 type and direction rules; no row, table, key or trigger changes.

ALTER TABLE wallet_transactions
    DROP CONSTRAINT ck_wallet_transactions_type,
    DROP CONSTRAINT ck_wallet_transactions_direction,
    ADD CONSTRAINT ck_wallet_transactions_type
        CHECK (type IN ('STARTING_BALANCE', 'ROULETTE_STAKE', 'ROULETTE_PAYOUT', 'LEARNING_REWARD', 'BALANCE_RESTORE')),
    ADD CONSTRAINT ck_wallet_transactions_direction
        CHECK ((type NOT IN ('STARTING_BALANCE', 'ROULETTE_PAYOUT', 'LEARNING_REWARD', 'BALANCE_RESTORE') OR amount > 0)
           AND (type <> 'ROULETTE_STAKE' OR amount < 0));
