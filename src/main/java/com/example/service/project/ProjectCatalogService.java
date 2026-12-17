package com.example.service.project;

import com.example.service.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.util.List;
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
        List<RemoteProjectResponse> result = projects.findByOwner(userId)
                .stream()
                .map(this::toResponse)
                .toList();
        log.info("[ProjectCatalog] list userId={} count={}", userId, result.size());
        return result;
    }

    @Override
    public RemoteProjectResponse detail(long userId, String projectId) {
        RemoteProjectResponse response = toResponse(requireOwner(userId, projectId));
        log.info("[ProjectCatalog] detail userId={} projectId={}", userId, projectId);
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

        long now = System.currentTimeMillis();
        Project existing = projects.findByOwnerAndClientProjectId(userId, clientProjectId).orElse(null);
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

        Project project = new Project(
                projectId,
                userId,
                clientProjectId,
                name.trim(),
                "PUBLISHED",
                plan.fileName(),
                plan.contentType(),
                plan.width(),
                plan.height(),
                plan.thumbnailFile(),
                finalGlbFile,
                existing == null ? null : existing.roomSummaryJson(),
                renderHash,
                renderUpdatedAt,
                Math.max(0, command.revision()),
                existing == null ? now : existing.createdAt(),
                now,
                existing == null ? now : (existing.publishedAt() == null ? now : existing.publishedAt())
        );

        if (existing == null) {
            projects.insert(project);
            log.info("[ProjectCatalog] sync-created userId={} projectId={} clientProjectId={}",
                    userId, projectId, clientProjectId);
        } else {
            projects.update(project);
            log.info("[ProjectCatalog] sync-updated userId={} projectId={} clientProjectId={}",
                    userId, projectId, clientProjectId);
        }
        return toResponse(project);
    }

    @Override
    public ProjectFile planFile(long userId, String projectId) {
        Project project = requireOwner(userId, projectId);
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
        Project project = requireOwner(userId, projectId);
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
        Project project = requireOwner(userId, projectId);
        if (project.finalGlbFile() == null) {
            throw ApiException.notFound("最终效果尚未生成");
        }
        return new ProjectFile(
                storage.resolve(project.id(), project.finalGlbFile()),
                "model/gltf-binary",
                project.finalGlbFile()
        );
    }

    private Project requireOwner(long userId, String projectId) {
        Project project = projects.findById(projectId)
                .orElseThrow(() -> ApiException.notFound("项目不存在"));
        if (project.ownerUserId() != userId) {
            throw ApiException.forbidden("无权访问该项目");
        }
        return project;
    }

    private RemoteProjectResponse toResponse(Project project) {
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
                project.renderUpdatedAt()
        );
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
}
