package com.example.service.project;

import com.example.service.common.ApiException;
import org.springframework.stereotype.Service;

@Service
public class ProjectAccessService {

    public static final String ROLE_OWNER = "OWNER";
    public static final String ROLE_EDITOR = "EDITOR";
    public static final String ROLE_VIEWER = "VIEWER";

    private final ProjectRepository projects;

    public ProjectAccessService(ProjectRepository projects) {
        this.projects = projects;
    }

    public record Access(Project project, String role) {
        public boolean canEdit() {
            return ROLE_OWNER.equals(role) || ROLE_EDITOR.equals(role);
        }

        public boolean isOwner() {
            return ROLE_OWNER.equals(role);
        }
    }

    public Access resolveById(long userId, String projectId) {
        Project project = projects.findById(projectId)
                .orElseThrow(() -> ApiException.notFound("项目不存在"));
        return resolve(userId, project);
    }

    public Access resolveByClientId(long userId, String clientProjectId) {
        Project project = projects.findAccessibleByClientProjectId(userId, clientProjectId)
                .orElseGet(() -> projects.findByOwnerAndClientProjectId(userId, clientProjectId)
                        .orElseThrow(() -> ApiException.notFound("项目不存在或尚未发布")));
        return resolve(userId, project);
    }

    public Access requireOwner(Access access) {
        if (!access.isOwner()) {
            throw ApiException.forbidden("需要项目所有者权限");
        }
        return access;
    }

    public Access requireEditor(Access access) {
        if (!access.canEdit()) {
            throw ApiException.forbidden("需要项目所有者或协作者权限");
        }
        return access;
    }

    public static String normalizeRole(String raw) {
        String role = raw == null ? "" : raw.trim().toUpperCase(java.util.Locale.ROOT);
        if (!ROLE_OWNER.equals(role) && !ROLE_EDITOR.equals(role) && !ROLE_VIEWER.equals(role)) {
            throw ApiException.badRequest("成员角色必须是 OWNER / EDITOR / VIEWER");
        }
        return role;
    }

    private Access resolve(long userId, Project project) {
        if (project.ownerUserId() == userId) {
            return new Access(project, ROLE_OWNER);
        }
        String role = projects.findMemberRole(project.id(), userId)
                .orElseThrow(() -> ApiException.forbidden("无权访问该项目"));
        return new Access(project, role);
    }
}
