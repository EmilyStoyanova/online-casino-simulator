package com.casino.user.service;

import java.util.UUID;

import com.casino.user.dto.ReducedMotion;
import com.casino.user.dto.UserPreferences;
import com.casino.user.repository.UserPreferencesRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The signed-in user's preferences ({@code GET/PUT /api/v1/users/me/preferences}, W6-4). The user id always
 * comes from the session. A user who never changed them gets {@link UserPreferences#DEFAULTS}.
 */
@Service
public class UserPreferencesService {

    private final UserPreferencesRepository repository;

    public UserPreferencesService(UserPreferencesRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public UserPreferences getPreferences(UUID userId) {
        return repository.findReducedMotion(userId).map(value -> new UserPreferences(ReducedMotion.valueOf(value)))
                .orElse(UserPreferences.DEFAULTS);
    }

    /** Replaces the preferences (already validated) and returns them as stored. */
    @Transactional
    public UserPreferences updatePreferences(UUID userId, UserPreferences preferences) {
        repository.save(userId, preferences.reducedMotion().name());
        return preferences;
    }
}
