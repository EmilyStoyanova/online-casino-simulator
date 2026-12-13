package com.casino.learning.entity;

import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;

/**
 * A predefined quiz ({@code learning_quizzes}, V12). Written only by the private seed, read-only here; never
 * linked to a video.
 */
@Entity
@Immutable
@Table(name = "learning_quizzes")
public class LearningQuiz {

    @Id
    private UUID id;

    @Column(nullable = false)
    private String slug;

    @Column(nullable = false)
    private String topic;

    @Column(name = "title_en", nullable = false)
    private String titleEn;

    @Column(name = "title_bg", nullable = false)
    private String titleBg;

    @Column(name = "description_en", nullable = false)
    private String descriptionEn;

    @Column(name = "description_bg", nullable = false)
    private String descriptionBg;

    @Column(name = "sort_order", nullable = false)
    private short sortOrder;

    @Column(nullable = false)
    private boolean published;

    /** For JPA. */
    protected LearningQuiz() {
    }

    public UUID getId() {
        return id;
    }

    public String getSlug() {
        return slug;
    }

    public String getTopic() {
        return topic;
    }

    public String getTitleEn() {
        return titleEn;
    }

    public String getTitleBg() {
        return titleBg;
    }

    public String getDescriptionEn() {
        return descriptionEn;
    }

    public String getDescriptionBg() {
        return descriptionBg;
    }

    public boolean isPublished() {
        return published;
    }
}
