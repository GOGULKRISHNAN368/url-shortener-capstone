package com.gogul.urlshortener.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Optional;

import com.gogul.urlshortener.model.UserRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class UserRepository {

    private static final String USER_COLUMNS = "id, google_id, name, email, profile_picture, created_at, updated_at, last_login_at";
    private final JdbcTemplate jdbcTemplate;

    public UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UserRecord upsertGoogleUser(String googleId, String name, String email, String profilePicture) {
        String sql = """
                INSERT INTO users (google_id, name, email, profile_picture, created_at, updated_at, last_login_at)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                ON CONFLICT (google_id) DO UPDATE SET
                    name = EXCLUDED.name,
                    email = EXCLUDED.email,
                    profile_picture = EXCLUDED.profile_picture,
                    updated_at = CURRENT_TIMESTAMP,
                    last_login_at = CURRENT_TIMESTAMP
                RETURNING %s
                """.formatted(USER_COLUMNS);
        return jdbcTemplate.queryForObject(sql, this::mapUser, googleId, name, email, profilePicture);
    }

    public Optional<UserRecord> findById(long id) {
        return jdbcTemplate.query(
                        "SELECT " + USER_COLUMNS + " FROM users WHERE id = ?",
                        this::mapUser,
                        id)
                .stream()
                .findFirst();
    }

    private UserRecord mapUser(ResultSet resultSet, int rowNumber) throws SQLException {
        return new UserRecord(
                resultSet.getLong("id"),
                resultSet.getString("google_id"),
                resultSet.getString("name"),
                resultSet.getString("email"),
                resultSet.getString("profile_picture"),
                resultSet.getObject("created_at", java.time.OffsetDateTime.class),
                resultSet.getObject("updated_at", java.time.OffsetDateTime.class),
                resultSet.getObject("last_login_at", java.time.OffsetDateTime.class));
    }
}
