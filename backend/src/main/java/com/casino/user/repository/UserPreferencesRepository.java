package com.casino.user.repository;

import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** {@code user_preferences} (V14): one row per user, created at the first change. */
@Repository
public class UserPreferencesRepository {

    private final JdbcClient jdbc;

    public UserPreferencesRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The stored reduced-motion value, empty if the user never changed the preferences. */
    public Optional<String> findReducedMotion(UUID userId) {
        return jdbc.sql("SELECT reduced_motion FROM user_preferences WHERE user_id = :userId")
                .param("userId", userId).query(String.class).optional();
    }

    /** Creates or replaces the user's row in one atomic statement. */
    public void save(UUID userId, String reducedMotion) {
        jdbc.sql("""
                        INSERT INTO user_preferences (user_id, reduced_motion) VALUES (:userId, :reducedMotion)
                        ON CONFLICT (user_id) DO UPDATE SET reduced_motion = EXCLUDED.reduced_motion, updated_at = now()""")
                .param("userId", userId).param("reducedMotion", reducedMotion).update();
    }

    /** Deletes the user's row (account deletion). */
    public void delete(UUID userId) {
        jdbc.sql("DELETE FROM user_preferences WHERE user_id = :userId").param("userId", userId).update();
    }
}
