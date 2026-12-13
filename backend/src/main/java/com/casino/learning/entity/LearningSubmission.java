package com.casino.learning.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import com.casino.learning.model.RewardStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import org.hibernate.annotations.Immutable;
import org.springframework.data.domain.Persistable;

/**
 * One graded quiz submission ({@code learning_submissions}, V12), stored once with its result and reward
 * status in the transaction that also writes the reward's ledger entry. Never changed afterwards (append-only
 * trigger), so a repeated request returns exactly this result.
 */
@Entity
@Immutable
@Table(name = "learning_submissions")
public class LearningSubmission implements Persistable<UUID> {

    @Id
    private UUID id;

    @Column(name = "user_id", nullable = false, updatable = false)
    private UUID userId;

    @Column(name = "quiz_id", nullable = false, updatable = false)
    private UUID quizId;

    @Column(name = "request_id", nullable = false, updatable = false)
    private UUID requestId;

    @Column(name = "question_ids", nullable = false, updatable = false)
    private UUID[] questionIds;

    @Column(nullable = false, updatable = false)
    private short[] answers;

    @Column(name = "correct_count", nullable = false, updatable = false)
    private short correctCount;

    @Column(nullable = false, updatable = false)
    private boolean passed;

    @Enumerated(EnumType.STRING)
    @Column(name = "reward_status", nullable = false, updatable = false)
    private RewardStatus rewardStatus;

    @Column(name = "reward_coins", updatable = false)
    private Integer rewardCoins;

    @Column(name = "reward_transaction_id", updatable = false)
    private Long rewardTransactionId;

    @Column(name = "submitted_at", nullable = false, updatable = false)
    private Instant submittedAt;

    @Transient
    private boolean persisted;

    /** For JPA. */
    protected LearningSubmission() {
    }

    /**
     * @param questionIds         the quiz's questions in quiz order
     * @param answers             the chosen original option index (0–3) of each question, in the same order
     * @param rewardTransactionId the ledger entry of a {@link RewardStatus#GRANTED} reward, otherwise {@code null}
     */
    public LearningSubmission(UUID id, UUID userId, UUID quizId, UUID requestId, List<UUID> questionIds, List<Integer> answers,
                              int correctCount, boolean passed, RewardStatus rewardStatus, Integer rewardCoins,
                              Long rewardTransactionId, Instant submittedAt) {
        if (questionIds.isEmpty() || questionIds.size() != answers.size()) {
            throw new IllegalArgumentException("One answer per question is required");
        }
        this.id = Objects.requireNonNull(id, "id");
        this.userId = Objects.requireNonNull(userId, "userId");
        this.quizId = Objects.requireNonNull(quizId, "quizId");
        this.requestId = Objects.requireNonNull(requestId, "requestId");
        this.questionIds = questionIds.toArray(UUID[]::new);
        this.answers = new short[answers.size()];
        for (int i = 0; i < answers.size(); i++) {
            this.answers[i] = answers.get(i).shortValue();
        }
        this.correctCount = (short) correctCount;
        this.passed = passed;
        this.rewardStatus = Objects.requireNonNull(rewardStatus, "rewardStatus");
        this.rewardCoins = rewardCoins;
        this.rewardTransactionId = rewardTransactionId;
        this.submittedAt = Objects.requireNonNull(submittedAt, "submittedAt").truncatedTo(ChronoUnit.MICROS);
    }

    @Override
    public UUID getId() {
        return id;
    }

    /** {@code true} until inserted or loaded, so Spring Data inserts it directly. */
    @Override
    public boolean isNew() {
        return !persisted;
    }

    @PostPersist
    @PostLoad
    void markPersisted() {
        persisted = true;
    }

    public UUID getQuizId() {
        return quizId;
    }

    public List<UUID> getQuestionIds() {
        return List.of(questionIds);
    }

    public List<Integer> getAnswers() {
        Integer[] values = new Integer[answers.length];
        for (int i = 0; i < answers.length; i++) {
            values[i] = (int) answers[i];
        }
        return List.of(values);
    }

    public int getCorrectCount() {
        return correctCount;
    }

    public boolean isPassed() {
        return passed;
    }

    public RewardStatus getRewardStatus() {
        return rewardStatus;
    }

    public Integer getRewardCoins() {
        return rewardCoins;
    }
}
