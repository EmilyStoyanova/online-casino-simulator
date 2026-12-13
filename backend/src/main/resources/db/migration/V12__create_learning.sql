-- V12: Educational Academy quizzes (module `learning`, docs/plans/week-07-08-learning.md).
--
-- Schema only. The quizzes and their answer keys are not in the repository: they are loaded by the private,
-- git-ignored seed infrastructure/academy/private/learning-quizzes.sql (format and procedure:
-- infrastructure/academy/README.md), which can be run repeatedly.
--
-- - Videos are a static frontend list: nothing here links a quiz to a video, so no reward can depend on
--   watching one.
-- - Question ids are stable: a submission stores the answered question ids and the chosen original option
--   index of each, in the same order, plus its result. A stored result never changes, whatever later
--   corrections the seed makes to a question.
-- - One reward per player and quiz: the partial unique index on rewarded submissions, the wallet's
--   idempotency key "learning-reward:<quizId>" and the wallet row lock taken first by every submission.
-- - A repeated request (same Idempotency-Key) returns the stored submission: unique (user_id, request_id).
-- - The wallet gains the credit type LEARNING_REWARD (replaces the V8 type and direction rules).

CREATE TABLE learning_quizzes (
    id             UUID         PRIMARY KEY,
    slug           VARCHAR(60)  NOT NULL,
    topic          VARCHAR(20)  NOT NULL,
    title_en       VARCHAR(120) NOT NULL,
    title_bg       VARCHAR(120) NOT NULL,
    description_en VARCHAR(500) NOT NULL,
    description_bg VARCHAR(500) NOT NULL,
    sort_order     SMALLINT     NOT NULL DEFAULT 0,
    published      BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uq_learning_quizzes_slug  UNIQUE (slug),
    CONSTRAINT ck_learning_quizzes_slug  CHECK (slug ~ '^[a-z0-9-]{3,60}$'),
    CONSTRAINT ck_learning_quizzes_topic CHECK (topic IN ('SPORTS', 'AUTOMOTIVE', 'GEOGRAPHY'))
);

CREATE TRIGGER trg_learning_quizzes_updated_at BEFORE UPDATE ON learning_quizzes
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE learning_questions (
    id            UUID           PRIMARY KEY,
    quiz_id       UUID           NOT NULL,
    position      SMALLINT       NOT NULL,
    prompt_en     VARCHAR(500)   NOT NULL,
    prompt_bg     VARCHAR(500)   NOT NULL,
    options_en    VARCHAR(200)[] NOT NULL,
    options_bg    VARCHAR(200)[] NOT NULL,
    correct_index SMALLINT       NOT NULL,
    created_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ    NOT NULL DEFAULT now(),
    CONSTRAINT fk_learning_questions_quiz     FOREIGN KEY (quiz_id) REFERENCES learning_quizzes (id) ON DELETE RESTRICT,
    CONSTRAINT uq_learning_questions_position UNIQUE (quiz_id, position),
    CONSTRAINT ck_learning_questions_position CHECK (position BETWEEN 1 AND 50),
    CONSTRAINT ck_learning_questions_options  CHECK (cardinality(options_en) = 4 AND array_position(options_en, NULL) IS NULL
                                                 AND cardinality(options_bg) = 4 AND array_position(options_bg, NULL) IS NULL),
    CONSTRAINT ck_learning_questions_correct  CHECK (correct_index BETWEEN 0 AND 3)
);

CREATE TRIGGER trg_learning_questions_updated_at BEFORE UPDATE ON learning_questions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE learning_submissions (
    id                    UUID        PRIMARY KEY,
    user_id               UUID        NOT NULL,
    quiz_id               UUID        NOT NULL,
    request_id            UUID        NOT NULL,       -- the client's Idempotency-Key
    question_ids          UUID[]      NOT NULL,       -- answered questions, in quiz order
    answers               SMALLINT[]  NOT NULL,       -- chosen original option index per question
    correct_count         SMALLINT    NOT NULL,
    passed                BOOLEAN     NOT NULL,
    reward_status         VARCHAR(24) NOT NULL,
    reward_coins          INTEGER,                    -- only for GRANTED
    reward_transaction_id BIGINT,                     -- the LEARNING_REWARD ledger entry, only for GRANTED
    submitted_at          TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_learning_submissions_user    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE RESTRICT,
    CONSTRAINT fk_learning_submissions_quiz    FOREIGN KEY (quiz_id) REFERENCES learning_quizzes (id) ON DELETE RESTRICT,
    CONSTRAINT fk_learning_submissions_reward  FOREIGN KEY (reward_transaction_id) REFERENCES wallet_transactions (id) ON DELETE RESTRICT,
    CONSTRAINT uq_learning_submissions_request UNIQUE (user_id, request_id),
    CONSTRAINT uq_learning_submissions_reward  UNIQUE (reward_transaction_id),
    CONSTRAINT ck_learning_submissions_answers CHECK (cardinality(question_ids) BETWEEN 1 AND 50
                                                  AND cardinality(answers) = cardinality(question_ids)
                                                  AND correct_count BETWEEN 0 AND cardinality(question_ids)),
    CONSTRAINT ck_learning_submissions_status  CHECK (reward_status IN ('GRANTED', 'ALREADY_REWARDED', 'DAILY_LIMIT_REACHED', 'NOT_PASSED')
                                                  AND (reward_status = 'NOT_PASSED') = (NOT passed)),
    -- A ledger entry and a positive amount exist exactly for granted rewards.
    CONSTRAINT ck_learning_submissions_reward  CHECK ((reward_status = 'GRANTED') = (reward_transaction_id IS NOT NULL)
                                                  AND (reward_transaction_id IS NULL) = (reward_coins IS NULL)
                                                  AND (reward_coins IS NULL OR reward_coins > 0))
);

-- Submissions are a record: never changed or deleted (reject_row_change() from V9).
CREATE TRIGGER trg_learning_submissions_append_only BEFORE UPDATE OR DELETE ON learning_submissions
    FOR EACH ROW EXECUTE FUNCTION reject_row_change();

-- At most one reward per player and quiz, ever.
CREATE UNIQUE INDEX uq_learning_submissions_rewarded ON learning_submissions (user_id, quiz_id) WHERE reward_transaction_id IS NOT NULL;
-- The daily submission limit per quiz.
CREATE INDEX ix_learning_submissions_user_quiz ON learning_submissions (user_id, quiz_id, submitted_at);

ALTER TABLE wallet_transactions
    DROP CONSTRAINT ck_wallet_transactions_type,
    DROP CONSTRAINT ck_wallet_transactions_direction,
    ADD CONSTRAINT ck_wallet_transactions_type
        CHECK (type IN ('STARTING_BALANCE', 'ROULETTE_STAKE', 'ROULETTE_PAYOUT', 'LEARNING_REWARD')),
    ADD CONSTRAINT ck_wallet_transactions_direction
        CHECK ((type NOT IN ('STARTING_BALANCE', 'ROULETTE_PAYOUT', 'LEARNING_REWARD') OR amount > 0)
           AND (type <> 'ROULETTE_STAKE' OR amount < 0));
