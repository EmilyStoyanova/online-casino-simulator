package com.casino.learning.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import javax.sql.DataSource;

import com.casino.Concurrency;
import com.casino.ReadOnlyScripts;
import com.casino.TestAccounts;
import com.casino.TestDatabase;
import com.casino.TestcontainersConfiguration;
import com.casino.learning.LearningTestData;
import com.casino.learning.dto.LearningQuizView;
import com.casino.learning.dto.LearningSubmissionRequest.Answer;
import com.casino.learning.dto.LearningSubmissionResult;
import com.casino.learning.exception.InvalidAnswersException;
import com.casino.learning.exception.LearningNotFoundException;
import com.casino.learning.exception.SubmissionLimitReachedException;
import com.casino.learning.model.RewardStatus;
import com.casino.wallet.dto.WalletOperation;
import com.casino.wallet.dto.WalletTransactionType;
import com.casino.wallet.exception.IdempotencyKeyReusedException;
import com.casino.wallet.service.WalletService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Academy quizzes on PostgreSQL with the default rules (80 %, 100 coins, 3 submissions per quiz and 200 reward
 * coins per day): grading, the wallet reward, idempotent and concurrent submissions, limits, answer secrecy
 * and rollback. After every test the wallets are reconciled by {@code verify-wallets.sql}.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class LearningServiceIT {

    @Autowired
    private LearningService learning;

    @Autowired
    private WalletService walletService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private DataSource dataSource;

    @Autowired
    private TestDatabase testDatabase;

    private UUID player;
    private UUID quiz;

    @BeforeEach
    void setUp() {
        player = new TestAccounts(jdbc, passwordEncoder).activePlayerWithWallet("learner@example.com", "correct-horse-battery", walletService);
        quiz = LearningTestData.insertQuiz(jdbc, "probability", 10);
    }

    @AfterEach
    void reconcileAndReset() throws SQLException {
        try (Connection connection = dataSource.getConnection()) {
            assertThat(ReadOnlyScripts.run(connection, "verify-wallets.sql").get(0)).as("verify-wallets.sql").isEqualTo("0,0,0,0");
        } finally {
            testDatabase.reset();
        }
    }

    @Test
    void eightOfTenPassesAndCreditsOneHundredCoinsOnceThenPracticeOnly() {
        LearningSubmissionResult first = submit(quiz, 8);
        assertThat(first.correctCount()).isEqualTo(8);
        assertThat(first.questionCount()).isEqualTo(10);
        assertThat(first.passed()).isTrue();
        assertThat(first.rewardStatus()).isEqualTo(RewardStatus.GRANTED);
        assertThat(first.rewardCoins()).isEqualTo(100);
        assertThat(first.balance()).isEqualTo(1100L);
        assertThat(rewardEntries()).isEqualTo(1);

        LearningSubmissionResult again = submit(quiz, 10);
        assertThat(again.rewardStatus()).isEqualTo(RewardStatus.ALREADY_REWARDED);
        assertThat(again.rewardCoins()).isNull();
        assertThat(walletService.getBalance(player)).isEqualTo(1100L);
        assertThat(rewardEntries()).isEqualTo(1);
    }

    @Test
    void sevenOfTenFailsWithoutCoins() {
        LearningSubmissionResult failed = submit(quiz, 7);
        assertThat(failed.passed()).isFalse();
        assertThat(failed.rewardStatus()).isEqualTo(RewardStatus.NOT_PASSED);
        assertThat(walletService.getBalance(player)).isEqualTo(1000L);
    }

    @Test
    void theSameRequestReturnsTheStoredResultAndAnotherAnswerWithItsKeyIsRefused() {
        UUID key = UUID.randomUUID();
        LearningSubmissionResult first = learning.submit(player, quiz, key, answers(quiz, 9));
        LearningSubmissionResult replay = learning.submit(player, quiz, key, answers(quiz, 9));

        assertThat(replay.submissionId()).isEqualTo(first.submissionId());
        assertThat(replay.rewardStatus()).isEqualTo(RewardStatus.GRANTED);
        assertThat(replay.balance()).isNull();
        assertThat(rewardEntries()).isEqualTo(1);
        assertThatThrownBy(() -> learning.submit(player, quiz, key, answers(quiz, 3))).isInstanceOf(IdempotencyKeyReusedException.class);
        assertThat(submissions()).isEqualTo(1);
    }

    @Test
    void tenParallelCopiesOfOneRequestStoreOneSubmissionAndOneReward() throws InterruptedException {
        UUID key = UUID.randomUUID();
        List<Answer> answers = answers(quiz, 10);

        List<LearningSubmissionResult> results = Concurrency.runTogether(10, () -> learning.submit(player, quiz, key, answers));

        assertThat(results).extracting(LearningSubmissionResult::submissionId).containsOnly(results.getFirst().submissionId());
        assertThat(results).filteredOn(result -> result.balance() != null).hasSize(1);
        assertThat(submissions()).isEqualTo(1);
        assertThat(rewardEntries()).isEqualTo(1);
    }

    @Test
    void parallelPassingSubmissionsWithDifferentKeysRewardOnce() throws InterruptedException {
        List<Answer> answers = answers(quiz, 10);

        List<LearningSubmissionResult> results = Concurrency.runTogether(3, () -> learning.submit(player, quiz, UUID.randomUUID(), answers));

        assertThat(results).extracting(LearningSubmissionResult::rewardStatus)
                .containsExactlyInAnyOrder(RewardStatus.GRANTED, RewardStatus.ALREADY_REWARDED, RewardStatus.ALREADY_REWARDED);
        assertThat(walletService.getBalance(player)).isEqualTo(1100L);
    }

    @Test
    void theFourthSubmissionOfADayIsRefused() {
        for (int i = 0; i < 3; i++) {
            submit(quiz, 0);
        }
        assertThatThrownBy(() -> submit(quiz, 10)).isInstanceOf(SubmissionLimitReachedException.class);
        assertThat(learning.listQuizzes(player)).singleElement().satisfies(summary -> assertThat(summary.submissionsLeftToday()).isZero());
    }

    @Test
    void rewardsStopAtTwoHundredCoinsADayByTheLedgerEntries() {
        UUID second = LearningTestData.insertQuiz(jdbc, "programming", 10);
        UUID third = LearningTestData.insertQuiz(jdbc, "security", 10);

        assertThat(submit(quiz, 10).rewardStatus()).isEqualTo(RewardStatus.GRANTED);
        assertThat(submit(second, 10).rewardStatus()).isEqualTo(RewardStatus.GRANTED);
        LearningSubmissionResult capped = submit(third, 10);

        assertThat(capped.passed()).isTrue();
        assertThat(capped.rewardStatus()).isEqualTo(RewardStatus.DAILY_LIMIT_REACHED);
        assertThat(walletService.getBalance(player)).isEqualTo(1200L);
        assertThat(rewardEntries()).isEqualTo(2);
    }

    @Test
    void answersMustCoverEveryQuestionOfTheQuizExactlyOnce() {
        List<Answer> nine = new ArrayList<>(answers(quiz, 10).subList(0, 9));
        assertThatThrownBy(() -> learning.submit(player, quiz, UUID.randomUUID(), nine)).isInstanceOf(InvalidAnswersException.class);

        List<Answer> duplicate = new ArrayList<>(nine);
        duplicate.add(nine.getFirst());
        assertThatThrownBy(() -> learning.submit(player, quiz, UUID.randomUUID(), duplicate)).isInstanceOf(InvalidAnswersException.class);

        List<Answer> foreign = new ArrayList<>(nine);
        foreign.add(new Answer(UUID.randomUUID(), 0));
        assertThatThrownBy(() -> learning.submit(player, quiz, UUID.randomUUID(), foreign)).isInstanceOf(InvalidAnswersException.class);
        assertThat(submissions()).isZero();
    }

    @Test
    void unpublishedAndUnknownQuizzesAreNotFound() {
        jdbc.update("UPDATE learning_quizzes SET published = FALSE WHERE id = ?", quiz);

        assertThat(learning.listQuizzes(player)).isEmpty();
        assertThatThrownBy(() -> learning.getQuiz(player, quiz)).isInstanceOf(LearningNotFoundException.class);
        assertThatThrownBy(() -> submit(quiz, 10)).isInstanceOf(LearningNotFoundException.class);
        assertThatThrownBy(() -> learning.getQuiz(player, UUID.randomUUID())).isInstanceOf(LearningNotFoundException.class);
    }

    @Test
    void aQuizIsShownWithStableIdsAndWithoutTheAnswerKey() {
        LearningQuizView view = learning.getQuiz(player, quiz);

        assertThat(view.questions()).hasSize(10);
        assertThat(view.questions()).extracting(LearningQuizView.Question::id)
                .containsExactlyInAnyOrderElementsOf(LearningTestData.questionIds(jdbc, quiz));
        assertThat(view.questions()).allSatisfy(question -> assertThat(question.options())
                .extracting(LearningQuizView.Option::index).containsExactlyInAnyOrder(0, 1, 2, 3));
        // The DTOs have no field that could carry the key.
        assertThat(LearningQuizView.Question.class.getRecordComponents()).extracting(c -> c.getName())
                .containsExactly("id", "promptEn", "promptBg", "options");
        assertThat(LearningQuizView.Option.class.getRecordComponents()).extracting(c -> c.getName())
                .containsExactly("index", "en", "bg");
    }

    @Test
    void aFailedRewardRollsBackTheWholeSubmission() {
        // A ledger entry already uses the reward key with other values: the credit fails inside the submission.
        walletService.credit(player, new WalletOperation(WalletTransactionType.LEARNING_REWARD, 7, "learning-reward:" + quiz, "conflict"));

        assertThatThrownBy(() -> submit(quiz, 10)).isInstanceOf(IdempotencyKeyReusedException.class);

        assertThat(submissions()).isZero();
        assertThat(walletService.getBalance(player)).isEqualTo(1007L);
    }

    @Test
    void submissionsAreAppendOnly() {
        submit(quiz, 10);
        assertThatThrownBy(() -> jdbc.update("UPDATE learning_submissions SET passed = FALSE")).hasMessageContaining("append-only");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM learning_submissions")).hasMessageContaining("append-only");
    }

    // ------------------------------------------------------------------ helpers

    private LearningSubmissionResult submit(UUID quizId, int correct) {
        return learning.submit(player, quizId, UUID.randomUUID(), answers(quizId, correct));
    }

    private List<Answer> answers(UUID quizId, int correct) {
        return LearningTestData.answers(jdbc, quizId, correct).stream().map(pair -> new Answer((UUID) pair[0], (Integer) pair[1])).toList();
    }

    private int rewardEntries() {
        return jdbc.queryForObject("SELECT count(*) FROM wallet_transactions WHERE type = 'LEARNING_REWARD'", Integer.class);
    }

    private int submissions() {
        return jdbc.queryForObject("SELECT count(*) FROM learning_submissions", Integer.class);
    }
}
