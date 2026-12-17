package com.example.service.project;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class ProjectRepository {

    private static final RowMapper<Project> ROW_MAPPER = (rs, rowNum) -> {
        int planWidth = rs.getInt("plan_width");
        Integer width = rs.wasNull() ? null : planWidth;
        int planHeight = rs.getInt("plan_height");
        Integer height = rs.wasNull() ? null : planHeight;
        long publishedAt = rs.getLong("published_at");
        Long published = rs.wasNull() ? null : publishedAt;
        long renderUpdatedAtValue = rs.getLong("render_updated_at");
        Long renderUpdatedAt = rs.wasNull() ? null : renderUpdatedAtValue;

        return new Project(
                rs.getString("id"),
                rs.getLong("owner_user_id"),
                rs.getString("client_project_id"),
                rs.getString("name"),
                rs.getString("status"),
                rs.getString("plan_file"),
                rs.getString("plan_content_type"),
                width,
                height,
                rs.getString("thumbnail_file"),
                rs.getString("final_glb_file"),
                rs.getString("room_summary_json"),
                rs.getString("render_hash"),
                renderUpdatedAt,
                rs.getInt("revision"),
                rs.getLong("created_at"),
                rs.getLong("updated_at"),
                published
        );
    };

    private final JdbcTemplate jdbc;

    public ProjectRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<Project> findByOwner(long ownerUserId) {
        return jdbc.query(
                "SELECT * FROM projects WHERE owner_user_id = ? ORDER BY updated_at DESC",
                ROW_MAPPER,
                ownerUserId
        );
    }

    public Optional<Project> findById(String id) {
        return jdbc.query(
                "SELECT * FROM projects WHERE id = ?",
                ROW_MAPPER,
                id
        ).stream().findFirst();
    }

    public Optional<Project> findByOwnerAndClientProjectId(long ownerUserId, String clientProjectId) {
        return jdbc.query(
                "SELECT * FROM projects WHERE owner_user_id = ? AND client_project_id = ?",
                ROW_MAPPER,
                ownerUserId,
                clientProjectId
        ).stream().findFirst();
    }

    public void insert(Project project) {
        jdbc.update(
                "INSERT INTO projects " +
                        "(id, owner_user_id, client_project_id, name, status, plan_file, plan_content_type, " +
                        "plan_width, plan_height, thumbnail_file, final_glb_file, room_summary_json, " +
                        "render_hash, render_updated_at, " +
                        "revision, created_at, updated_at, published_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                project.id(),
                project.ownerUserId(),
                project.clientProjectId(),
                project.name(),
                project.status(),
                project.planFile(),
                project.planContentType(),
                project.planWidth(),
                project.planHeight(),
                project.thumbnailFile(),
                project.finalGlbFile(),
                project.roomSummaryJson(),
                project.renderHash(),
                project.renderUpdatedAt(),
                project.revision(),
                project.createdAt(),
                project.updatedAt(),
                project.publishedAt()
        );
    }

    public void update(Project project) {
        jdbc.update(
                "UPDATE projects SET name = ?, status = ?, plan_file = ?, plan_content_type = ?, " +
                        "plan_width = ?, plan_height = ?, thumbnail_file = ?, final_glb_file = ?, " +
                        "room_summary_json = ?, render_hash = ?, render_updated_at = ?, revision = ?, " +
                        "updated_at = ?, published_at = ? WHERE id = ?",
                project.name(),
                project.status(),
                project.planFile(),
                project.planContentType(),
                project.planWidth(),
                project.planHeight(),
                project.thumbnailFile(),
                project.finalGlbFile(),
                project.roomSummaryJson(),
                project.renderHash(),
                project.renderUpdatedAt(),
                project.revision(),
                project.updatedAt(),
                project.publishedAt(),
                project.id()
        );
    }
}
