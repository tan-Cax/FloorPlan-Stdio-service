package com.example.service.project;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public class ProjectShareRepository {

    private static final RowMapper<ProjectShare> ROW_MAPPER = (rs, rowNum) -> {
        long expires = rs.getLong("expires_at");
        Long expiresAt = rs.wasNull() ? null : expires;
        long revoked = rs.getLong("revoked_at");
        Long revokedAt = rs.wasNull() ? null : revoked;
        return new ProjectShare(
                rs.getLong("id"),
                rs.getString("project_id"),
                rs.getString("token_hash"),
                expiresAt,
                revokedAt,
                rs.getInt("access_count"),
                rs.getLong("created_by"),
                rs.getLong("created_at")
        );
    };

    private final JdbcTemplate jdbc;

    public ProjectShareRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public void insert(
            String projectId,
            String tokenHash,
            Long expiresAt,
            long createdBy,
            long now
    ) {
        jdbc.update(
                "INSERT INTO project_shares " +
                        "(project_id, token_hash, expires_at, revoked_at, access_count, created_by, created_at) " +
                        "VALUES (?, ?, ?, NULL, 0, ?, ?)",
                projectId,
                tokenHash,
                expiresAt,
                createdBy,
                now
        );
    }

    public Optional<ProjectShare> findByTokenHash(String tokenHash) {
        return jdbc.query(
                "SELECT * FROM project_shares WHERE token_hash = ?",
                ROW_MAPPER,
                tokenHash
        ).stream().findFirst();
    }

    public Optional<ProjectShare> findLatestByProject(String projectId) {
        return jdbc.query(
                "SELECT * FROM project_shares WHERE project_id = ? ORDER BY id DESC LIMIT 1",
                ROW_MAPPER,
                projectId
        ).stream().findFirst();
    }

    public int revokeAll(String projectId, long now) {
        return jdbc.update(
                "UPDATE project_shares SET revoked_at = ? WHERE project_id = ? AND revoked_at IS NULL",
                now,
                projectId
        );
    }

    public void incrementAccess(long shareId) {
        jdbc.update(
                "UPDATE project_shares SET access_count = access_count + 1 WHERE id = ?",
                shareId
        );
    }
}
