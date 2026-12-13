package com.casino.auth.repository;

import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * The stored HTTP sessions of a user (Spring Session JDBC, V2). {@code PRINCIPAL_NAME} is the user id
 * ({@code SessionSignInService}); the attributes are deleted with their session ({@code ON DELETE CASCADE}).
 */
@Repository
public class UserSessionRepository {

    private final JdbcClient jdbc;

    public UserSessionRepository(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Deletes every session of the user, on every device; their next request is anonymous. Returns how many. */
    public int deleteAll(UUID userId) {
        return jdbc.sql("DELETE FROM spring_session WHERE principal_name = :principal")
                .param("principal", userId.toString()).update();
    }
}
