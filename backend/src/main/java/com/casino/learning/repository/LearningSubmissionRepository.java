package com.casino.learning.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.casino.learning.entity.LearningSubmission;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Insert and read access to the submissions ({@code learning_submissions}, append-only). */
public interface LearningSubmissionRepository extends Repository<LearningSubmission, UUID> {

    /** Inserts and flushes, so a database rule fails inside the caller's transaction. */
    LearningSubmission saveAndFlush(LearningSubmission submission);

    /** The submission of a player's request, for idempotent replays ({@code uq_learning_submissions_request}). */
    Optional<LearningSubmission> findByUserIdAndRequestId(UUID userId, UUID requestId);

    long countByUserIdAndQuizIdAndSubmittedAtGreaterThanEqual(UUID userId, UUID quizId, Instant since);

    boolean existsByUserIdAndQuizIdAndRewardTransactionIdIsNotNull(UUID userId, UUID quizId);

    @Query("select s.quizId from LearningSubmission s where s.userId = :userId and s.rewardTransactionId is not null")
    List<UUID> findRewardedQuizIds(@Param("userId") UUID userId);

    /** Quiz ids of the player's submissions since {@code since}, one entry per submission. */
    @Query("select s.quizId from LearningSubmission s where s.userId = :userId and s.submittedAt >= :since")
    List<UUID> findQuizIdsSubmittedSince(@Param("userId") UUID userId, @Param("since") Instant since);
}
