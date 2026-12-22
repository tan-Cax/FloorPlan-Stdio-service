package com.example.service.appversion;

import com.example.service.appversion.dto.AppVersionResponse;
import com.example.service.appversion.dto.LatestVersionResponse;
import com.example.service.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;

@Service
public class AppVersionService {

    private static final Logger log = LoggerFactory.getLogger(AppVersionService.class);
    private static final Set<String> PLATFORMS = Set.of("android", "windows");
    private static final int MAX_NOTES_LENGTH = 2000;

    private final AppVersionRepository versions;
    private final AppVersionStorage storage;

    public AppVersionService(AppVersionRepository versions, AppVersionStorage storage) {
        this.versions = versions;
        this.storage = storage;
    }

    public List<AppVersionResponse> list(String platform) {
        return versions.findAll(normalizePlatformOrNull(platform))
                .stream()
                .map(AppVersionResponse::from)
                .toList();
    }

    @Transactional
    public AppVersionResponse upload(
            String platformRaw,
            int versionCode,
            String versionNameRaw,
            String releaseNotesRaw,
            boolean forceUpdate,
            int minSupportedVersion,
            MultipartFile file
    ) {
        String platform = requirePlatform(platformRaw);
        if (versionCode <= 0 || versionCode > 2_000_000_000) {
            throw ApiException.badRequest("版本号 versionCode 必须是 1 ~ 2000000000 的整数");
        }
        String versionName = versionNameRaw == null ? "" : versionNameRaw.trim();
        if (versionName.isBlank()) {
            throw ApiException.badRequest("请填写版本名称");
        }
        if (versionName.length() > 60) {
            throw ApiException.badRequest("版本名称最多 60 个字符");
        }
        if (minSupportedVersion < 0 || minSupportedVersion > versionCode) {
            throw ApiException.badRequest("最低兼容版本必须在 0 ~ 当前 versionCode 之间");
        }
        String releaseNotes = releaseNotesRaw == null ? "" : releaseNotesRaw.trim();
        if (releaseNotes.length() > MAX_NOTES_LENGTH) {
            throw ApiException.badRequest("更新说明最多 " + MAX_NOTES_LENGTH + " 个字符");
        }
        if (versions.findByPlatformAndVersionCode(platform, versionCode).isPresent()) {
            throw ApiException.conflict("该平台版本号 " + versionCode + " 已存在");
        }
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("请选择安装包文件");
        }

        AppVersionStorage.StoredRelease stored = storage.save(platform, versionCode, file);
        long now = System.currentTimeMillis();
        try {
            AppVersion draft = new AppVersion(
                    0L,
                    platform,
                    versionCode,
                    versionName,
                    stored.fileName(),
                    stored.storagePath(),
                    stored.contentType(),
                    stored.sizeBytes(),
                    stored.sha256(),
                    releaseNotes,
                    forceUpdate,
                    minSupportedVersion,
                    AppVersion.STATUS_DRAFT,
                    now,
                    null
            );
            long id = versions.insert(draft);
            log.info("[AppVersion] upload id={} platform={} versionCode={} versionName={} sha256={} bytes={}",
                    id, platform, versionCode, versionName, stored.sha256(), stored.sizeBytes());
            return AppVersionResponse.from(versions.findById(id).orElse(draft));
        } catch (RuntimeException ex) {
            storage.delete(stored.storagePath());
            throw ex;
        }
    }

    @Transactional
    public AppVersionResponse publish(long id) {
        AppVersion version = require(id);
        if (AppVersion.STATUS_PUBLISHED.equals(version.status())) {
            return AppVersionResponse.from(version);
        }
        versions.offlineOtherPublished(version.platform(), id);
        long now = System.currentTimeMillis();
        versions.updateStatus(id, AppVersion.STATUS_PUBLISHED, now);
        log.info("[AppVersion] publish id={} platform={} versionCode={}", id, version.platform(), version.versionCode());
        return AppVersionResponse.from(require(id));
    }

    @Transactional
    public AppVersionResponse offline(long id) {
        AppVersion version = require(id);
        if (!AppVersion.STATUS_OFFLINE.equals(version.status())) {
            versions.updateStatus(id, AppVersion.STATUS_OFFLINE, version.publishedAt());
            log.info("[AppVersion] offline id={} platform={} versionCode={}", id, version.platform(), version.versionCode());
        }
        return AppVersionResponse.from(require(id));
    }

    @Transactional
    public void delete(long id) {
        AppVersion version = require(id);
        if (AppVersion.STATUS_PUBLISHED.equals(version.status())) {
            throw ApiException.badRequest("请先下线该版本再删除");
        }
        versions.deleteById(id);
        storage.delete(version.storagePath());
        log.info("[AppVersion] delete id={} platform={} versionCode={}", id, version.platform(), version.versionCode());
    }

    public LatestVersionResponse latest(String platformRaw, int currentVersionCode) {
        String platform = requirePlatform(platformRaw);
        int current = Math.max(0, currentVersionCode);
        AppVersion latest = versions.findLatestPublished(platform).orElse(null);
        if (latest == null) {
            return LatestVersionResponse.none(platform, current);
        }
        boolean hasUpdate = latest.versionCode() > current;
        boolean forceUpdate = hasUpdate
                && (latest.forceUpdate() || current < latest.minSupportedVersion());
        LatestVersionResponse.LatestRelease release = new LatestVersionResponse.LatestRelease(
                latest.id(),
                latest.versionCode(),
                latest.versionName(),
                latest.sizeBytes(),
                latest.sha256(),
                latest.releaseNotes() == null ? "" : latest.releaseNotes(),
                latest.forceUpdate(),
                latest.minSupportedVersion(),
                "/api/app/version/download/" + latest.id(),
                latest.publishedAt()
        );
        return new LatestVersionResponse(platform, current, hasUpdate, forceUpdate, release);
    }

    public ReleaseFile download(long id) {
        AppVersion version = require(id);
        if (!AppVersion.STATUS_PUBLISHED.equals(version.status())) {
            throw ApiException.notFound("版本不存在或已下线");
        }
        Path path = storage.resolve(version.storagePath());
        if (!Files.isRegularFile(path)) {
            throw ApiException.notFound("安装包文件不存在");
        }
        return new ReleaseFile(
                path,
                version.fileName(),
                version.contentType(),
                version.sizeBytes(),
                version.sha256(),
                version.versionCode(),
                version.versionName()
        );
    }

    private AppVersion require(long id) {
        return versions.findById(id)
                .orElseThrow(() -> ApiException.notFound("版本不存在"));
    }

    private static String normalizePlatformOrNull(String raw) {
        if (raw == null || raw.isBlank() || "all".equalsIgnoreCase(raw.trim())) {
            return null;
        }
        return requirePlatform(raw);
    }

    private static String requirePlatform(String raw) {
        String platform = raw == null ? "" : raw.trim().toLowerCase(Locale.ROOT);
        if (!PLATFORMS.contains(platform)) {
            throw ApiException.badRequest("platform 仅支持 android 或 windows");
        }
        return platform;
    }

    public record ReleaseFile(
            Path path,
            String fileName,
            String contentType,
            long sizeBytes,
            String sha256,
            int versionCode,
            String versionName
    ) {
    }
}
