package com.example.service.project;

import com.example.service.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class ProjectCatalogService implements ProjectCatalogUseCase {

    private static final Logger log = LoggerFactory.getLogger(ProjectCatalogService.class);

    private final ProjectRepository projects;
    private final ProjectAssetStorage storage;

    public ProjectCatalogService(ProjectRepository projects, ProjectAssetStorage storage) {
        this.projects = projects;
        this.storage = storage;
    }

    @Override
    public List<RemoteProjectResponse> list(long userId) {
        List<RemoteProjectResponse> result = projects.findAccessibleByUser(userId)
                .stream()
                .map(project -> toResponse(project, roleFor(userId, project)))
                .toList();
        log.info("[ProjectCatalog] list userId={} count={}", userId, result.size());
        return result;
    }

    @Override
    public RemoteProjectResponse detail(long userId, String projectId) {
        Access access = requireAccess(userId, projectId);
        RemoteProjectResponse response = toResponse(access.project(), access.role());
        log.info("[ProjectCatalog] detail userId={} projectId={} role={}", userId, projectId, access.role());
        return response;
    }

    @Override
    @Transactional
    public RemoteProjectResponse sync(long userId, ProjectSyncCommand command) {
        String clientProjectId = requireText(command.clientProjectId(), "clientProjectId");
        String name = requireText(command.name(), "name");
        if (name.length() > 80) {
            throw ApiException.badRequest("项目名称最多 80 个字符");
        }
        String summary = normalizeSummary(command.roomSummaryJson());

        long now = System.currentTimeMillis();
        Project existing = projects.findByOwnerAndClientProjectId(userId, clientProjectId).orElse(null);
        if (existing == null) {
            // 协作者本地同步同一 clientProjectId 时也允许更新（按可访问项目定位）
            existing = projects.findAccessibleByClientProjectId(userId, clientProjectId).orElse(null);
            if (existing != null && !canEdit(userId, existing)) {
                throw ApiException.forbidden("无权更新该项目");
            }
        }
        String projectId = existing == null ? newId() : existing.id();

        ProjectAssetStorage.StoredPlan plan = storage.savePlan(projectId, command.plan());
        if (command.thumbnail() != null && !command.thumbnail().isEmpty()) {
            storage.saveThumbnail(projectId, command.thumbnail());
        }

        String finalGlbFile = existing == null ? null : existing.finalGlbFile();
        String renderHash = existing == null ? null : existing.renderHash();
        Long renderUpdatedAt = existing == null ? null : existing.renderUpdatedAt();
        if (command.finalGlb() != null && !command.finalGlb().isEmpty()) {
            ProjectAssetStorage.StoredRender render = storage.saveFinalGlb(projectId, command.finalGlb());
            finalGlbFile = render.fileName();
            String suppliedHash = command.renderHash();
            renderHash = suppliedHash != null && !suppliedHash.isBlank()
                    ? suppliedHash.trim()
                    : render.sha256();
            renderUpdatedAt = command.renderUpdatedAt() != null ? command.renderUpdatedAt() : now;
            log.info("[ProjectCatalog] sync-render projectId={} bytes={} hash={}",
                    projectId, render.bytes(), renderHash);
        }

        String roomSummary = summary != null
                ? summary
                : (existing == null ? null : existing.roomSummaryJson());

        Project project = new Project(
                projectId,
                existing == null ? userId : existing.ownerUserId(),
                clientProjectId,
                name.trim(),
                "PUBLISHED",
                plan.fileName(),
                plan.contentType(),
                plan.width(),
                plan.height(),
                plan.thumbnailFile(),
                finalGlbFile,
                roomSummary,
                renderHash,
                renderUpdatedAt,
                Math.max(0, command.revision()),
                existing == null ? now : existing.createdAt(),
                now,
                existing == null ? now : (existing.publishedAt() == null ? now : existing.publishedAt())
        );

        if (existing == null) {
            projects.insert(project);
            projects.insertMember(projectId, userId, "OWNER", now);
            log.info("[ProjectCatalog] sync-created userId={} projectId={} clientProjectId={}",
                    userId, projectId, clientProjectId);
        } else {
            projects.update(project);
            if (existing.ownerUserId() == userId) {
                projects.insertMember(projectId, userId, "OWNER", now);
            }
            log.info("[ProjectCatalog] sync-updated userId={} projectId={} clientProjectId={}",
                    userId, projectId, clientProjectId);
        }
        String role = existing == null ? "OWNER" : roleFor(userId, project);
        return toResponse(project, role);
    }

    @Override
    public ProjectFile planFile(long userId, String projectId) {
        Project project = requireAccess(userId, projectId).project();
        if (project.planFile() == null) {
            throw ApiException.notFound("项目没有户型图");
        }
        return new ProjectFile(
                storage.resolve(project.id(), project.planFile()),
                project.planContentType() == null ? "image/png" : project.planContentType(),
                project.planFile()
        );
    }

    @Override
    public ProjectFile thumbnailFile(long userId, String projectId) {
        Project project = requireAccess(userId, projectId).project();
        String file = project.thumbnailFile() == null ? project.planFile() : project.thumbnailFile();
        if (file == null) {
            throw ApiException.notFound("项目没有缩略图");
        }
        return new ProjectFile(
                storage.resolve(project.id(), file),
                "image/png",
                file
        );
    }

    @Override
    public ProjectFile finalFile(long userId, String projectId) {
        Project project = requireAccess(userId, projectId).project();
        if (project.finalGlbFile() == null) {
            throw ApiException.notFound("最终效果尚未生成");
        }
        return new ProjectFile(
                storage.resolve(project.id(), project.finalGlbFile()),
                "model/gltf-binary",
                project.finalGlbFile()
        );
    }

    public Access requireAccess(long userId, String projectId) {
        Project project = projects.findById(projectId)
                .orElseThrow(() -> ApiException.notFound("项目不存在"));
        String role = roleFor(userId, project);
        if (role == null) {
            throw ApiException.forbidden("无权访问该项目");
        }
        return new Access(project, role);
    }

    private String roleFor(long userId, Project project) {
        if (project.ownerUserId() == userId) {
            return "OWNER";
        }
        return projects.findMemberRole(project.id(), userId).orElse(null);
    }

    private boolean canEdit(long userId, Project project) {
        String role = roleFor(userId, project);
        return "OWNER".equals(role) || "EDITOR".equals(role);
    }

    private RemoteProjectResponse toResponse(Project project, String role) {
        String base = "/api/projects/" + project.id();
        return new RemoteProjectResponse(
                project.id(),
                project.clientProjectId(),
                project.name(),
                project.status(),
                project.planFile() == null ? null : base + "/plan",
                project.thumbnailFile() == null ? (project.planFile() == null ? null : base + "/thumbnail") : base + "/thumbnail",
                project.finalGlbFile() == null ? null : base + "/final",
                project.planWidth(),
                project.planHeight(),
                project.revision(),
                project.createdAt(),
                project.updatedAt(),
                project.publishedAt(),
                project.renderHash(),
                project.renderUpdatedAt(),
                role
        );
    }

    private static String normalizeSummary(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        if (value.length() > 100_000) {
            throw ApiException.badRequest("房间摘要过大");
        }
        try {
            var node = new ObjectMapper().readTree(value);
            if (node == null || !node.isArray()) {
                throw ApiException.badRequest("房间摘要必须是 JSON 数组");
            }
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw ApiException.badRequest("房间摘要不是合法 JSON");
        }
        return value;
    }

    private static String requireText(String value, String field) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest("缺少参数：" + field);
        }
        return value.trim();
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    public record Access(Project project, String role) {
    }
}
