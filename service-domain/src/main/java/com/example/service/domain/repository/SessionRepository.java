package com.example.service.domain.repository;

import com.example.service.domain.entity.Session;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class SessionRepository {

    private static final RowMapper<Session> SESSION_ROW_MAPPER = (rs, rowNum) -> {
        long lastSeen = rs.getLong("last_seen_at");
        Long lastSeenAt = rs.wasNull() ? null : lastSeen;

        long revoked = rs.getLong("revoked_at");
        Long revokedAt = rs.wasNull() ? null : revoked;

        return new Session(
                rs.getLong("id"),
                rs.getString("token_hash"),
                rs.getLong("user_id"),
                rs.getLong("created_at"),
                rs.getLong("expires_at"),
                lastSeenAt,
                revokedAt,
                rs.getString("user_agent"),
                rs.getString("ip")
        );
    };

    private final JdbcTemplate jdbc;

    public SessionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(String tokenHash,
                       long userId,
                       long createdAt,
                       long expiresAt,
                       String userAgent,
                       String ip) {
        jdbc.update(
                "INSERT INTO sessions " +
                        "(token_hash, user_id, created_at, expires_at, last_seen_at, user_agent, ip) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?)",
                tokenHash,
                userId,
                createdAt,
                expiresAt,
                createdAt,
                userAgent,
                ip
        );
    }

    public Optional<Session> findActive(String tokenHash, long now) {
        return jdbc.query(
                "SELECT id, token_hash, user_id, created_at, expires_at, " +
                        "last_seen_at, revoked_at, user_agent, ip " +
                        "FROM sessions " +
                        "WHERE token_hash = ? AND revoked_at IS NULL AND expires_at > ?",
                SESSION_ROW_MAPPER,
                tokenHash,
                now
        ).stream().findFirst();
    }

    public void touch(long sessionId, long now) {
        jdbc.update(
                "UPDATE sessions SET last_seen_at = ? WHERE id = ?",
                now,
                sessionId
        );
    }

    public void revoke(String tokenHash, long now) {
        jdbc.update(
                "UPDATE sessions SET revoked_at = ? " +
                        "WHERE token_hash = ? AND revoked_at IS NULL",
                now,
                tokenHash
        );
    }

    public int revokeAllForUser(long userId, long now) {
        return jdbc.update(
                "UPDATE sessions SET revoked_at = ? " +
                        "WHERE user_id = ? AND revoked_at IS NULL",
                now,
                userId
        );
    }

    public int revokeById(long sessionId, long now) {
        return jdbc.update(
                "UPDATE sessions SET revoked_at = ? " +
                        "WHERE id = ? AND revoked_at IS NULL",
                now,
                sessionId
        );
    }

    public int deleteExpired(long now) {
        return jdbc.update("DELETE FROM sessions WHERE expires_at <= ?", now);
    }

    public long countAll() {
        Long count = jdbc.queryForObject("SELECT COUNT(*) FROM sessions", Long.class);
        return count == null ? 0 : count;
    }

    public long countActive(long now) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM sessions WHERE revoked_at IS NULL AND expires_at > ?",
                Long.class,
                now
        );
        return count == null ? 0 : count;
    }

    public List<Session> findActivePage(long now, int limit, int offset) {
        return jdbc.query(
                "SELECT id, token_hash, user_id, created_at, expires_at, " +
                        "last_seen_at, revoked_at, user_agent, ip " +
                        "FROM sessions " +
                        "WHERE revoked_at IS NULL AND expires_at > ? " +
                        "ORDER BY COALESCE(last_seen_at, created_at) DESC " +
                        "LIMIT ? OFFSET ?",
                SESSION_ROW_MAPPER,
                now,
                limit,
                offset
        );
    }
}
