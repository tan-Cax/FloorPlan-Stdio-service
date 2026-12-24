package com.example.service.project;

import com.example.service.common.ApiException;
import com.example.service.project.dto.ProjectSchemeResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
    private final ProjectSchemeRepository schemes;

    public ProjectCatalogService(ProjectRepository projects, ProjectAssetStorage storage) {
        this(projects, storage, null);
    }

    @Autowired
    public ProjectCatalogService(
            ProjectRepository projects,
            ProjectAssetStorage storage,
            ProjectSchemeRepository schemes
    ) {
        this.projects = projects;
        this.storage = storage;
        this.schemes = schemes;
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

        if (schemes != null) {
            return syncScheme(userId, command, existing, projectId, plan, summary, now);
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

    @Override
    public List<ProjectSchemeResponse> listSchemes(long userId, String projectId) {
        Project project = requireAccess(userId, projectId).project();
        if (schemes == null) {
            return List.of();
        }
        String active = projects.findActiveSchemeId(project.id()).orElse("default");
        String base = "/api/projects/" + project.id() + "/schemes/";
        return schemes.findByProjectId(project.id()).stream()
                .map(scheme -> new ProjectSchemeResponse(
                        scheme.clientSchemeId(),
                        scheme.name(),
                        scheme.description() == null ? "" : scheme.description(),
                        scheme.revision(),
                        scheme.finalGlbFile() == null
                                ? null
                                : base + scheme.clientSchemeId() + "/final",
                        scheme.renderHash(),
                        scheme.renderUpdatedAt(),
                        scheme.publishedAt(),
                        scheme.clientSchemeId().equals(active)
                ))
                .toList();
    }

    @Override
    public ProjectFile schemeFinalFile(long userId, String projectId, String schemeId) {
        Project project = requireAccess(userId, projectId).project();
        if (schemes == null) {
            throw ApiException.notFound("方案不存在或未发布");
        }
        String key = normalizeSchemeKey(schemeId);
        ProjectScheme scheme = schemes.findByProjectIdAndClientSchemeId(project.id(), key)
                .orElseThrow(() -> ApiException.notFound("方案不存在或未发布"));
        if (scheme.finalGlbFile() == null || scheme.finalGlbFile().isBlank()) {
            throw ApiException.notFound("该方案暂无 3D 效果");
        }
        return new ProjectFile(
                storage.resolve(project.id(), scheme.finalGlbFile()),
                "model/gltf-binary",
                "model.glb"
        );
    }

    private RemoteProjectResponse syncScheme(
            long userId,
            ProjectSyncCommand command,
            Project existing,
            String projectId,
            ProjectAssetStorage.StoredPlan plan,
            String summary,
            long now
    ) {
        String schemeKey = normalizeSchemeKey(command.schemeId());
        ProjectScheme existingScheme = schemes
                .findByProjectIdAndClientSchemeId(projectId, schemeKey)
                .orElse(null);
        String schemeName = command.schemeName() == null || command.schemeName().isBlank()
                ? (existingScheme == null ? "方案1" : existingScheme.name())
                : normalizeSchemeName(command.schemeName());
        String schemeDescription = command.schemeDescription() == null
                ? (existingScheme == null || existingScheme.description() == null
                        ? ""
                        : existingScheme.description())
                : normalizeSchemeDescription(command.schemeDescription());

        String finalGlbFile = existingScheme == null ? null : existingScheme.finalGlbFile();
        String renderHash = existingScheme == null ? null : existingScheme.renderHash();
        Long renderUpdatedAt = existingScheme == null ? null : existingScheme.renderUpdatedAt();
        if (command.finalGlb() != null && !command.finalGlb().isEmpty()) {
            ProjectAssetStorage.StoredRender render =
                    storage.saveFinalGlb(projectId, schemeKey, command.finalGlb());
            finalGlbFile = render.fileName();
            String suppliedHash = command.renderHash();
            renderHash = suppliedHash != null && !suppliedHash.isBlank()
                    ? suppliedHash.trim()
                    : render.sha256();
            renderUpdatedAt = command.renderUpdatedAt() != null ? command.renderUpdatedAt() : now;
            log.info("[ProjectCatalog] sync-scheme-render projectId={} schemeId={} bytes={} hash={}",
                    projectId, schemeKey, render.bytes(), renderHash);
        }

        String roomSummary = summary != null
                ? summary
                : (existingScheme == null ? null : existingScheme.roomSummaryJson());
        Long schemePublishedAt = existingScheme != null && existingScheme.publishedAt() != null
                ? existingScheme.publishedAt()
                : now;
        Project project = new Project(
                projectId,
                existing == null ? userId : existing.ownerUserId(),
                command.clientProjectId().trim(),
                command.name().trim(),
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
        // 先写 projects 行，project_schemes.project_id 有外键约束；方案写入与防冲突依赖项目已存在。
        if (existing == null) {
            projects.insert(project);
            projects.insertMember(projectId, userId, "OWNER", now);
            log.info("[ProjectCatalog] sync-created userId={} projectId={} clientProjectId={} schemeId={}",
                    userId, projectId, command.clientProjectId().trim(), schemeKey);
        } else {
            projects.update(project);
            if (existing.ownerUserId() == userId) {
                projects.insertMember(projectId, userId, "OWNER", now);
            }
            log.info("[ProjectCatalog] sync-updated userId={} projectId={} clientProjectId={} schemeId={}",
                    userId, projectId, command.clientProjectId().trim(), schemeKey);
        }
        if (existingScheme == null) {
            schemes.insert(new ProjectScheme(
                    0L,
                    projectId,
                    schemeKey,
                    schemeName,
                    schemeDescription,
                    Math.max(0, command.revision()),
                    finalGlbFile,
                    renderHash,
                    renderUpdatedAt,
                    roomSummary,
                    "PUBLISHED",
                    schemePublishedAt,
                    now,
                    now
            ));
        } else {
            schemes.update(new ProjectScheme(
                    existingScheme.id(),
                    projectId,
                    schemeKey,
                    schemeName,
                    schemeDescription,
                    Math.max(0, command.revision()),
                    finalGlbFile,
                    renderHash,
                    renderUpdatedAt,
                    roomSummary,
                    "PUBLISHED",
                    schemePublishedAt,
                    existingScheme.createdAt(),
                    now
            ));
        }
        projects.updateActiveScheme(projectId, schemeKey, now);
        String role = existing == null ? "OWNER" : roleFor(userId, project);
        return toResponse(project, role);
    }

    private static String normalizeSchemeKey(String raw) {
        String value = raw == null || raw.isBlank() ? "default" : raw.trim();
        if (!value.matches("[A-Za-z0-9_-]{1,64}")) {
            throw ApiException.badRequest("非法的方案标识");
        }
        return value;
    }

    private static String normalizeSchemeName(String raw) {
        String value = raw == null || raw.isBlank() ? "方案1" : raw.trim();
        if (value.length() > 60) {
            throw ApiException.badRequest("方案名称最多 60 个字符");
        }
        return value;
    }

    private static String normalizeSchemeDescription(String raw) {
        if (raw == null) {
            return "";
        }
        String value = raw.trim();
        if (value.length() > 200) {
            throw ApiException.badRequest("方案说明最多 200 个字符");
        }
        return value;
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
