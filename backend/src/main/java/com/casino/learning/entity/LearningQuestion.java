package com.casino.learning.entity;

import java.util.List;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * One question of a quiz ({@code learning_questions}, V12): four options in English and Bulgarian and the
 * original index of the correct one. Written only by the private seed. The key never leaves the server.
 */
@Entity
@Immutable
@Table(name = "learning_questions")
public class LearningQuestion {

    @Id
    private UUID id;

    @Column(name = "quiz_id", nullable = false)
    private UUID quizId;

    @Column(nullable = false)
    private short position;

    @Column(name = "prompt_en", nullable = false)
    private String promptEn;

    @Column(name = "prompt_bg", nullable = false)
    private String promptBg;

    @Column(name = "options_en", nullable = false)
    private String[] optionsEn;

    @Column(name = "options_bg", nullable = false)
    private String[] optionsBg;

    @Column(name = "correct_index", nullable = false)
    private short correctIndex;

    /** For JPA. */
    protected LearningQuestion() {
    }

    public UUID getId() {
        return id;
    }

    public UUID getQuizId() {
        return quizId;
    }

    public int getPosition() {
        return position;
    }

    public String getPromptEn() {
        return promptEn;
    }

    public String getPromptBg() {
        return promptBg;
    }

    public List<String> getOptionsEn() {
        return List.of(optionsEn);
    }

    public List<String> getOptionsBg() {
        return List.of(optionsBg);
    }

    public int getCorrectIndex() {
        return correctIndex;
    }
}
