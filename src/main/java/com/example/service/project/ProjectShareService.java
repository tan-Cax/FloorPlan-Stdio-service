package com.example.service.project;

import com.example.service.auth.User;
import com.example.service.auth.UserRepository;
import com.example.service.common.ApiException;
import com.example.service.project.dto.ProjectShareResponse;
import com.example.service.project.dto.ProjectShareStatus;
import com.example.service.project.dto.ShareProjectResponse;
import com.example.service.project.dto.ShareSchemeResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

@Service
public class ProjectShareService {

    private static final Logger log = LoggerFactory.getLogger(ProjectShareService.class);
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int DEFAULT_EXPIRES_HOURS = 24 * 7;
    private static final int MAX_EXPIRES_HOURS = 24 * 365 * 5;

    private final ProjectRepository projects;
    private final ProjectShareRepository shares;
    private final UserRepository users;
    private final ProjectAssetStorage storage;
    private final ObjectMapper objectMapper;
    private final ProjectSchemeRepository schemes;

    public ProjectShareService(
            ProjectRepository projects,
            ProjectShareRepository shares,
            UserRepository users,
            ProjectAssetStorage storage,
            ObjectMapper objectMapper
    ) {
        this(projects, shares, users, storage, objectMapper, null);
    }

    @Autowired
    public ProjectShareService(
            ProjectRepository projects,
            ProjectShareRepository shares,
            UserRepository users,
            ProjectAssetStorage storage,
            ObjectMapper objectMapper,
            ProjectSchemeRepository schemes
    ) {
        this.projects = projects;
        this.shares = shares;
        this.users = users;
        this.storage = storage;
        this.objectMapper = objectMapper;
        this.schemes = schemes;
    }

    @Transactional
    public ProjectShareResponse create(ProjectAccessService.Access access, Integer expiresInHours) {
        requireEditor(access);
        int hours = expiresInHours == null ? DEFAULT_EXPIRES_HOURS : expiresInHours;
        if (hours <= 0) {
            throw ApiException.badRequest("分享有效期必须大于 0 小时");
        }
        if (hours > MAX_EXPIRES_HOURS) {
            throw ApiException.badRequest("分享有效期过长");
        }
        String token = newToken();
        long now = System.currentTimeMillis();
        long expiresAt = now + hours * 3_600_000L;
        shares.insert(access.project().id(), hashToken(token), expiresAt, access.project().ownerUserId(), now);
        log.info("[ProjectShare] create projectId={} actorRole={} expiresInHours={}",
                access.project().id(), access.role(), hours);
        return new ProjectShareResponse(token, "/share/" + token, expiresAt, now, hours);
    }

    public ProjectShareStatus status(ProjectAccessService.Access access) {
        ProjectShare share = shares.findLatestByProject(access.project().id()).orElse(null);
        if (share == null) {
            return ProjectShareStatus.empty();
        }
        return new ProjectShareStatus(
                share.isActive(System.currentTimeMillis()),
                share.expiresAt(),
                share.createdAt(),
                share.revokedAt(),
                share.accessCount()
        );
    }

    @Transactional
    public int revoke(ProjectAccessService.Access access) {
        requireEditor(access);
        int count = shares.revokeAll(access.project().id(), System.currentTimeMillis());
        log.info("[ProjectShare] revoke projectId={} count={}", access.project().id(), count);
        return count;
    }

    @Transactional
    public ShareProjectResponse publicInfo(String token) {
        ActiveShare active = requireActiveShare(token);
        shares.incrementAccess(active.share().id());
        Project project = projects.findById(active.share().projectId())
                .orElseThrow(() -> ApiException.notFound("项目不存在"));
        User owner = users.findById(project.ownerUserId()).orElse(null);
        JsonNode summary = parseRoomSummary(project.roomSummaryJson());
        String base = "/api/share/" + token;
        String thumbnailUrl = (project.thumbnailFile() == null && project.planFile() == null)
                ? null
                : base + "/thumbnail";
        List<ShareSchemeResponse> schemeResponses = new ArrayList<>();
        if (schemes != null) {
            String activeSchemeId = projects.findActiveSchemeId(project.id()).orElse("default");
            for (ProjectScheme scheme : schemes.findByProjectId(project.id())) {
                String schemeGlbUrl = scheme.finalGlbFile() == null || scheme.finalGlbFile().isBlank()
                        ? null
                        : base + "/schemes/" + scheme.clientSchemeId() + "/glb";
                schemeResponses.add(new ShareSchemeResponse(
                        scheme.clientSchemeId(),
                        scheme.name(),
                        scheme.description() == null ? "" : scheme.description(),
                        parseRoomSummary(scheme.roomSummaryJson()),
                        schemeGlbUrl,
                        thumbnailUrl,
                        scheme.publishedAt(),
                        scheme.clientSchemeId().equals(activeSchemeId)
                ));
            }
        }
        return new ShareProjectResponse(
                project.name(),
                owner == null ? "" : owner.nickname(),
                summary,
                project.finalGlbFile() == null ? null : base + "/glb",
                thumbnailUrl,
                active.share().expiresAt(),
                active.share().accessCount() + 1,
                schemeResponses
        );
    }

    private JsonNode parseRoomSummary(String roomSummaryJson) {
        JsonNode fallback = objectMapper.createArrayNode();
        if (roomSummaryJson == null || roomSummaryJson.isBlank()) {
            return fallback;
        }
        try {
            JsonNode parsed = objectMapper.readTree(roomSummaryJson);
            return parsed != null && parsed.isArray() ? parsed : fallback;
        } catch (Exception ignored) {
            return fallback;
        }
    }

    public ProjectFile publicSchemeGlb(String token, String schemeId) {
        ActiveShare active = requireActiveShare(token);
        Project project = projects.findById(active.share().projectId())
                .orElseThrow(() -> ApiException.notFound("项目不存在"));
        if (schemes == null || schemeId == null || schemeId.isBlank()) {
            throw ApiException.notFound("方案不存在或未发布");
        }
        ProjectScheme scheme = schemes.findByProjectIdAndClientSchemeId(project.id(), schemeId.trim())
                .orElseThrow(() -> ApiException.notFound("方案不存在或未发布"));
        if (scheme.finalGlbFile() == null || scheme.finalGlbFile().isBlank()) {
            throw ApiException.notFound("该方案暂未生成 3D 效果");
        }
        return new ProjectFile(
                storage.resolve(project.id(), scheme.finalGlbFile()),
                "model/gltf-binary",
                "model.glb"
        );
    }

    public ProjectFile publicGlb(String token) {
        ActiveShare active = requireActiveShare(token);
        Project project = projects.findById(active.share().projectId())
                .orElseThrow(() -> ApiException.notFound("项目不存在"));
        if (project.finalGlbFile() == null) {
            throw ApiException.notFound("项目暂未生成 3D 效果");
        }
        return new ProjectFile(
                storage.resolve(project.id(), project.finalGlbFile()),
                "model/gltf-binary",
                "model.glb"
        );
    }

    public ProjectFile publicThumbnail(String token) {
        ActiveShare active = requireActiveShare(token);
        Project project = projects.findById(active.share().projectId())
                .orElseThrow(() -> ApiException.notFound("项目不存在"));
        String file = project.thumbnailFile() == null ? project.planFile() : project.thumbnailFile();
        if (file == null) {
            throw ApiException.notFound("项目没有缩略图");
        }
        return new ProjectFile(
                storage.resolve(project.id(), file),
                project.thumbnailFile() == null
                        ? (project.planContentType() == null ? "image/png" : project.planContentType())
                        : "image/png",
                file
        );
    }

    private ActiveShare requireActiveShare(String token) {
        if (token == null || token.isBlank()) {
            throw ApiException.notFound("分享链接不存在");
        }
        ProjectShare share = shares.findByTokenHash(hashToken(token.trim()))
                .orElseThrow(() -> ApiException.notFound("分享链接不存在或已失效"));
        long now = System.currentTimeMillis();
        if (share.revokedAt() != null) {
            throw new ApiException(HttpStatus.GONE, "分享链接已被撤销");
        }
        if (share.expiresAt() != null && share.expiresAt() <= now) {
            throw new ApiException(HttpStatus.GONE, "分享链接已过期");
        }
        return new ActiveShare(share);
    }

    private static void requireEditor(ProjectAccessService.Access access) {
        if (!access.canEdit()) {
            throw ApiException.forbidden("需要项目所有者或协作者权限");
        }
    }

    private static String newToken() {
        byte[] bytes = new byte[24];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    private record ActiveShare(ProjectShare share) {
    }
}
