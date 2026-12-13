package com.casino.learning.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import com.casino.learning.entity.LearningQuestion;
import org.springframework.data.repository.Repository;

/** Read access to the quiz questions ({@code learning_questions}); only the private seed writes them. */
public interface LearningQuestionRepository extends Repository<LearningQuestion, UUID> {

    List<LearningQuestion> findByQuizIdOrderByPositionAsc(UUID quizId);

    List<LearningQuestion> findByQuizIdIn(Collection<UUID> quizIds);
}
