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

    public List<Project> findAccessibleByUser(long userId) {
        return jdbc.query(
                "SELECT p.* FROM projects p " +
                        "JOIN project_members m ON m.project_id = p.id " +
                        "WHERE m.user_id = ? ORDER BY p.updated_at DESC",
                ROW_MAPPER,
                userId
        );
    }

    public Optional<String> findMemberRole(String projectId, long userId) {
        return jdbc.query(
                "SELECT role FROM project_members WHERE project_id = ? AND user_id = ?",
                (rs, rowNum) -> rs.getString("role"),
                projectId,
                userId
        ).stream().findFirst();
    }

    public Optional<Project> findAccessibleByClientProjectId(long userId, String clientProjectId) {
        return jdbc.query(
                "SELECT p.* FROM projects p " +
                        "WHERE p.client_project_id = ? AND (" +
                        "p.owner_user_id = ? OR EXISTS (" +
                        "SELECT 1 FROM project_members m WHERE m.project_id = p.id AND m.user_id = ?" +
                        ")) ORDER BY p.updated_at DESC",
                ROW_MAPPER,
                clientProjectId,
                userId,
                userId
        ).stream().findFirst();
    }

    public void insertMember(String projectId, long userId, String role, long now) {
        jdbc.update(
                "INSERT OR IGNORE INTO project_members (project_id, user_id, role, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?)",
                projectId,
                userId,
                role,
                now,
                now
        );
    }

    public List<ProjectMember> listMembers(String projectId) {
        return jdbc.query(
                "SELECT project_id, user_id, role, created_at, updated_at " +
                        "FROM project_members WHERE project_id = ? ORDER BY " +
                        "CASE role WHEN 'OWNER' THEN 0 WHEN 'EDITOR' THEN 1 ELSE 2 END, user_id",
                (rs, rowNum) -> new ProjectMember(
                        rs.getString("project_id"),
                        rs.getLong("user_id"),
                        rs.getString("role"),
                        rs.getLong("created_at"),
                        rs.getLong("updated_at")
                ),
                projectId
        );
    }

    public Optional<ProjectMember> findMember(String projectId, long userId) {
        return jdbc.query(
                "SELECT project_id, user_id, role, created_at, updated_at " +
                        "FROM project_members WHERE project_id = ? AND user_id = ?",
                (rs, rowNum) -> new ProjectMember(
                        rs.getString("project_id"),
                        rs.getLong("user_id"),
                        rs.getString("role"),
                        rs.getLong("created_at"),
                        rs.getLong("updated_at")
                ),
                projectId,
                userId
        ).stream().findFirst();
    }

    public int countMembersByRole(String projectId, String role) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM project_members WHERE project_id = ? AND role = ?",
                Integer.class,
                projectId,
                role
        );
        return count == null ? 0 : count;
    }

    public void updateMemberRole(String projectId, long userId, String role, long now) {
        jdbc.update(
                "UPDATE project_members SET role = ?, updated_at = ? WHERE project_id = ? AND user_id = ?",
                role,
                now,
                projectId,
                userId
        );
    }

    public void deleteMember(String projectId, long userId) {
        jdbc.update(
                "DELETE FROM project_members WHERE project_id = ? AND user_id = ?",
                projectId,
                userId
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

    public Optional<String> findActiveSchemeId(String projectId) {
        return jdbc.query(
                "SELECT active_scheme_id FROM projects WHERE id = ?",
                (rs, rowNum) -> {
                    String value = rs.getString("active_scheme_id");
                    return value == null ? "" : value;
                },
                projectId
        ).stream().map(String::trim).filter(value -> !value.isEmpty()).findFirst();
    }

    public void updateActiveScheme(String projectId, String schemeId, long now) {
        jdbc.update(
                "UPDATE projects SET active_scheme_id = ?, updated_at = ? WHERE id = ?",
                schemeId,
                now,
                projectId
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
