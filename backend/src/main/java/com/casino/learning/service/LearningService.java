package com.casino.learning.service;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.casino.learning.config.LearningProperties;
import com.casino.learning.dto.LearningQuizSummary;
import com.casino.learning.dto.LearningQuizView;
import com.casino.learning.dto.LearningSubmissionRequest;
import com.casino.learning.dto.LearningSubmissionResult;
import com.casino.learning.entity.LearningQuestion;
import com.casino.learning.entity.LearningQuiz;
import com.casino.learning.entity.LearningSubmission;
import com.casino.learning.exception.InvalidAnswersException;
import com.casino.learning.exception.LearningNotFoundException;
import com.casino.learning.exception.SubmissionLimitReachedException;
import com.casino.learning.model.QuizRules;
import com.casino.learning.model.RewardStatus;
import com.casino.learning.repository.LearningQuestionRepository;
import com.casino.learning.repository.LearningQuizRepository;
import com.casino.learning.repository.LearningSubmissionRepository;
import com.casino.wallet.dto.WalletOperation;
import com.casino.wallet.dto.WalletOperationResult;
import com.casino.wallet.dto.WalletTransactionType;
import com.casino.wallet.exception.IdempotencyKeyReusedException;
import com.casino.wallet.service.WalletService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Academy quizzes: the catalogue, a quiz to answer and the graded submission with its reward.
 *
 * <p>A submission runs in one transaction that first locks the player's wallet ({@link WalletService#lockWallet}),
 * exactly like a roulette spin, so every coin-relevant request of one player is serialized: the idempotent
 * replay lookup, the daily limits and "one reward per quiz" are checked and applied atomically. Duplicate
 * rewards are also excluded by the partial unique index {@code uq_learning_submissions_rewarded} and the
 * wallet idempotency key {@code learning-reward:<quizId>}. Any exception rolls back the submission and the
 * ledger entry together. The correct answers never leave this class.
 */
@Service
public class LearningService {

    private final LearningQuizRepository quizzes;
    private final LearningQuestionRepository questions;
    private final LearningSubmissionRepository submissions;
    private final WalletService walletService;
    private final LearningProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public LearningService(LearningQuizRepository quizzes, LearningQuestionRepository questions,
                           LearningSubmissionRepository submissions, WalletService walletService,
                           LearningProperties properties, Clock clock) {
        this.quizzes = quizzes;
        this.questions = questions;
        this.submissions = submissions;
        this.walletService = walletService;
        this.properties = properties;
        this.clock = clock;
    }

    /** Published quizzes in display order with the player's standing. */
    @Transactional(readOnly = true)
    public List<LearningQuizSummary> listQuizzes(UUID userId) {
        Objects.requireNonNull(userId, "userId");
        List<LearningQuiz> published = quizzes.findByPublishedTrueOrderBySortOrderAscSlugAsc();
        Map<UUID, Long> questionCounts = questions.findByQuizIdIn(published.stream().map(LearningQuiz::getId).toList()).stream()
                .collect(Collectors.groupingBy(LearningQuestion::getQuizId, Collectors.counting()));
        Set<UUID> rewarded = new HashSet<>(submissions.findRewardedQuizIds(userId));
        Map<UUID, Long> today = submissions.findQuizIdsSubmittedSince(userId, startOfToday()).stream()
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return published.stream()
                .filter(quiz -> questionCounts.getOrDefault(quiz.getId(), 0L) > 0)
                .map(quiz -> summary(quiz, questionCounts.get(quiz.getId()).intValue(), rewarded.contains(quiz.getId()),
                        today.getOrDefault(quiz.getId(), 0L)))
                .toList();
    }

    /** A published quiz with its questions and options shuffled; never the correct answers. */
    @Transactional(readOnly = true)
    public LearningQuizView getQuiz(UUID userId, UUID quizId) {
        Objects.requireNonNull(userId, "userId");
        LearningQuiz quiz = quizzes.findByIdAndPublishedTrue(quizId).orElseThrow(LearningNotFoundException::new);
        List<LearningQuestion> items = questions.findByQuizIdOrderByPositionAsc(quiz.getId());
        if (items.isEmpty()) {
            throw new LearningNotFoundException();
        }
        long today = submissions.countByUserIdAndQuizIdAndSubmittedAtGreaterThanEqual(userId, quizId, startOfToday());
        List<LearningQuizView.Question> shown = new ArrayList<>();
        for (LearningQuestion question : items) {
            List<LearningQuizView.Option> options = new ArrayList<>();
            for (int index = 0; index < QuizRules.OPTION_COUNT; index++) {
                options.add(new LearningQuizView.Option(index, question.getOptionsEn().get(index), question.getOptionsBg().get(index)));
            }
            Collections.shuffle(options, random);
            shown.add(new LearningQuizView.Question(question.getId(), question.getPromptEn(), question.getPromptBg(), options));
        }
        Collections.shuffle(shown, random);
        boolean rewarded = submissions.existsByUserIdAndQuizIdAndRewardTransactionIdIsNotNull(userId, quizId);
        return new LearningQuizView(summary(quiz, items.size(), rewarded, today), shown);
    }

    /**
     * Grades the player's answers and, on the first pass within today's limit, credits the reward. The same
     * request id with the same answers returns the stored result without any change.
     *
     * @throws LearningNotFoundException            if the quiz is unknown or unpublished
     * @throws InvalidAnswersException              if the answers do not cover every question exactly once
     * @throws IdempotencyKeyReusedException        if the request id belongs to another submission
     * @throws SubmissionLimitReachedException      if today's submissions for this quiz are used
     * @throws com.casino.wallet.exception.BalanceLimitExceededException if the reward would exceed the maximum
     *                                              balance (nothing is stored)
     * @throws com.casino.wallet.exception.WalletBusyException if the wallet stayed locked too long
     */
    @Transactional
    public LearningSubmissionResult submit(UUID userId, UUID quizId, UUID requestId, List<LearningSubmissionRequest.Answer> answers) {
        Objects.requireNonNull(userId, "userId");
        Objects.requireNonNull(quizId, "quizId");
        Objects.requireNonNull(requestId, "requestId");
        Map<UUID, Integer> chosen = new HashMap<>();
        for (LearningSubmissionRequest.Answer answer : answers) {
            if (chosen.put(answer.questionId(), answer.optionIndex()) != null) {
                throw new InvalidAnswersException();
            }
        }

        walletService.lockWallet(userId);

        var earlier = submissions.findByUserIdAndRequestId(userId, requestId);
        if (earlier.isPresent()) {
            if (!sameSubmission(earlier.get(), quizId, chosen)) {
                throw new IdempotencyKeyReusedException();
            }
            return result(earlier.get(), null);
        }

        LearningQuiz quiz = quizzes.findByIdAndPublishedTrue(quizId).orElseThrow(LearningNotFoundException::new);
        List<LearningQuestion> items = questions.findByQuizIdOrderByPositionAsc(quiz.getId());
        if (items.isEmpty()) {
            throw new LearningNotFoundException();
        }
        if (chosen.size() != items.size() || !items.stream().map(LearningQuestion::getId).allMatch(chosen::containsKey)) {
            throw new InvalidAnswersException();
        }

        Instant now = clock.instant();
        Instant today = startOfToday();
        if (submissions.countByUserIdAndQuizIdAndSubmittedAtGreaterThanEqual(userId, quizId, today) >= properties.dailySubmissionLimit()) {
            throw new SubmissionLimitReachedException(Duration.between(now, today.plus(Duration.ofDays(1))));
        }

        List<UUID> questionIds = items.stream().map(LearningQuestion::getId).toList();
        List<Integer> answerList = questionIds.stream().map(chosen::get).toList();
        int correct = (int) items.stream().filter(question -> chosen.get(question.getId()) == question.getCorrectIndex()).count();
        boolean passed = QuizRules.passed(correct, items.size(), properties.passPercent());

        RewardStatus status = rewardStatus(userId, quizId, passed, today);
        UUID submissionId = UUID.randomUUID();
        Integer coins = null;
        Long transactionId = null;
        Long balance = null;
        if (status == RewardStatus.GRANTED) {
            coins = properties.rewardCoins();
            WalletOperationResult credit = walletService.credit(userId, new WalletOperation(WalletTransactionType.LEARNING_REWARD,
                    coins, "learning-reward:" + quizId, submissionId.toString()));
            if (credit.replayed()) {
                // The quiz has no rewarded submission, so its key cannot have been used.
                throw new IllegalStateException("A learning reward entry already existed");
            }
            transactionId = credit.transactionId();
            balance = credit.balanceAfter();
        }
        LearningSubmission saved = submissions.saveAndFlush(new LearningSubmission(submissionId, userId, quizId, requestId,
                questionIds, answerList, correct, passed, status, coins, transactionId, now));
        return result(saved, balance);
    }

    private RewardStatus rewardStatus(UUID userId, UUID quizId, boolean passed, Instant today) {
        if (!passed) {
            return RewardStatus.NOT_PASSED;
        }
        if (submissions.existsByUserIdAndQuizIdAndRewardTransactionIdIsNotNull(userId, quizId)) {
            return RewardStatus.ALREADY_REWARDED;
        }
        // By the reward entries' own timestamps (the wallet is locked, so the sum cannot change meanwhile).
        long rewardedToday = walletService.sumOfEntriesSince(userId, WalletTransactionType.LEARNING_REWARD, today);
        if (rewardedToday + properties.rewardCoins() > properties.dailyRewardLimit()) {
            return RewardStatus.DAILY_LIMIT_REACHED;
        }
        return RewardStatus.GRANTED;
    }

    private static boolean sameSubmission(LearningSubmission stored, UUID quizId, Map<UUID, Integer> chosen) {
        if (!stored.getQuizId().equals(quizId) || stored.getQuestionIds().size() != chosen.size()) {
            return false;
        }
        for (int i = 0; i < stored.getQuestionIds().size(); i++) {
            if (!stored.getAnswers().get(i).equals(chosen.get(stored.getQuestionIds().get(i)))) {
                return false;
            }
        }
        return true;
    }

    private LearningQuizSummary summary(LearningQuiz quiz, int questionCount, boolean rewarded, long submittedToday) {
        return new LearningQuizSummary(quiz.getId(), quiz.getSlug(), quiz.getTopic(), quiz.getTitleEn(), quiz.getTitleBg(),
                quiz.getDescriptionEn(), quiz.getDescriptionBg(), questionCount, properties.passPercent(), properties.rewardCoins(),
                rewarded, (int) Math.max(0, properties.dailySubmissionLimit() - submittedToday));
    }

    private static LearningSubmissionResult result(LearningSubmission submission, Long balance) {
        return new LearningSubmissionResult(submission.getId(), submission.getQuizId(), submission.getCorrectCount(),
                submission.getQuestionIds().size(), submission.isPassed(), submission.getRewardStatus(), submission.getRewardCoins(),
                balance);
    }

    /** Start of the current UTC day: the boundary of the daily limits. */
    private Instant startOfToday() {
        return LocalDate.now(clock.withZone(ZoneOffset.UTC)).atStartOfDay(ZoneOffset.UTC).toInstant();
    }
}
