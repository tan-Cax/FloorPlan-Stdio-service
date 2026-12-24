package com.example.service.project;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class ProjectSchemeRepository {

    private static final RowMapper<ProjectScheme> ROW_MAPPER = (rs, rowNum) -> {
        long renderUpdatedAtValue = rs.getLong("render_updated_at");
        Long renderUpdatedAt = rs.wasNull() ? null : renderUpdatedAtValue;
        long publishedAtValue = rs.getLong("published_at");
        Long publishedAt = rs.wasNull() ? null : publishedAtValue;
        return new ProjectScheme(
                rs.getLong("id"),
                rs.getString("project_id"),
                rs.getString("client_scheme_id"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getInt("revision"),
                rs.getString("final_glb_file"),
                rs.getString("render_hash"),
                renderUpdatedAt,
                rs.getString("room_summary_json"),
                rs.getString("status"),
                publishedAt,
                rs.getLong("created_at"),
                rs.getLong("updated_at")
        );
    };

    private final JdbcTemplate jdbc;

    public ProjectSchemeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ProjectScheme> findByProjectId(String projectId) {
        return jdbc.query(
                "SELECT * FROM project_schemes WHERE project_id = ? ORDER BY id ASC",
                ROW_MAPPER,
                projectId
        );
    }

    public Optional<ProjectScheme> findByProjectIdAndClientSchemeId(String projectId, String clientSchemeId) {
        return jdbc.query(
                "SELECT * FROM project_schemes WHERE project_id = ? AND client_scheme_id = ?",
                ROW_MAPPER,
                projectId,
                clientSchemeId
        ).stream().findFirst();
    }

    public void insert(ProjectScheme scheme) {
        jdbc.update(
                "INSERT INTO project_schemes " +
                        "(project_id, client_scheme_id, name, description, revision, final_glb_file, " +
                        "render_hash, render_updated_at, room_summary_json, status, published_at, " +
                        "created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                scheme.projectId(),
                scheme.clientSchemeId(),
                scheme.name(),
                scheme.description(),
                scheme.revision(),
                scheme.finalGlbFile(),
                scheme.renderHash(),
                scheme.renderUpdatedAt(),
                scheme.roomSummaryJson(),
                scheme.status(),
                scheme.publishedAt(),
                scheme.createdAt(),
                scheme.updatedAt()
        );
    }

    public void update(ProjectScheme scheme) {
        jdbc.update(
                "UPDATE project_schemes SET name = ?, description = ?, revision = ?, final_glb_file = ?, " +
                        "render_hash = ?, render_updated_at = ?, room_summary_json = ?, status = ?, " +
                        "published_at = ?, updated_at = ? WHERE id = ?",
                scheme.name(),
                scheme.description(),
                scheme.revision(),
                scheme.finalGlbFile(),
                scheme.renderHash(),
                scheme.renderUpdatedAt(),
                scheme.roomSummaryJson(),
                scheme.status(),
                scheme.publishedAt(),
                scheme.updatedAt(),
                scheme.id()
        );
    }
}
