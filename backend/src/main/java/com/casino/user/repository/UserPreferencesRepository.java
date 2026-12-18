package com.casino.user.repository;

import java.util.Optional;
import java.util.UUID;

import com.casino.user.dto.ReducedMotion;
import com.casino.user.dto.UserPreferences;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** {@code user_preferences} (V14, V15): one row per user, created at the first change. */
@Repository
public class UserPreferencesRepository {

    private final JdbcClient jdbc;

    public UserPreferencesRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** The stored preferences, empty if the user never changed them. */
    public Optional<UserPreferences> find(UUID userId) {
        return jdbc.sql("SELECT reduced_motion, sound_enabled FROM user_preferences WHERE user_id = :userId")
                .param("userId", userId)
                .query((rs, rowNum) -> new UserPreferences(ReducedMotion.valueOf(rs.getString("reduced_motion")),
                        rs.getBoolean("sound_enabled")))
                .optional();
    }

    /** Creates or replaces the user's row in one atomic statement. */
    public void save(UUID userId, UserPreferences preferences) {
        jdbc.sql("""
                        INSERT INTO user_preferences (user_id, reduced_motion, sound_enabled)
                        VALUES (:userId, :reducedMotion, :soundEnabled)
                        ON CONFLICT (user_id) DO UPDATE SET reduced_motion = EXCLUDED.reduced_motion,
                            sound_enabled = EXCLUDED.sound_enabled, updated_at = now()""")
                .param("userId", userId).param("reducedMotion", preferences.reducedMotion().name())
                .param("soundEnabled", preferences.soundEnabled()).update();
    }

    /** Deletes the user's row (account deletion). */
    public void delete(UUID userId) {
        jdbc.sql("DELETE FROM user_preferences WHERE user_id = :userId").param("userId", userId).update();
    }
}
