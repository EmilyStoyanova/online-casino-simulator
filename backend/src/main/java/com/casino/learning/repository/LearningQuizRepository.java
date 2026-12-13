package com.casino.learning.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.casino.learning.entity.LearningQuiz;
import org.springframework.data.repository.Repository;

/** Read access to the quizzes ({@code learning_quizzes}); only the private seed writes them. */
public interface LearningQuizRepository extends Repository<LearningQuiz, UUID> {

    Optional<LearningQuiz> findByIdAndPublishedTrue(UUID id);

    List<LearningQuiz> findByPublishedTrueOrderBySortOrderAscSlugAsc();
}
