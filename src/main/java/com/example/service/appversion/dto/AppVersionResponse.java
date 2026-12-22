package com.example.service.appversion.dto;

import com.example.service.appversion.AppVersion;

public record AppVersionResponse(
        long id,
        String platform,
        int versionCode,
        String versionName,
        String fileName,
        long sizeBytes,
        String sha256,
        String releaseNotes,
        boolean forceUpdate,
        int minSupportedVersion,
        String status,
        long createdAt,
        Long publishedAt,
        String downloadUrl
) {
    public static AppVersionResponse from(AppVersion version) {
        return new AppVersionResponse(
                version.id(),
                version.platform(),
                version.versionCode(),
                version.versionName(),
                version.fileName(),
                version.sizeBytes(),
                version.sha256(),
                version.releaseNotes() == null ? "" : version.releaseNotes(),
                version.forceUpdate(),
                version.minSupportedVersion(),
                version.status(),
                version.createdAt(),
                version.publishedAt(),
                AppVersion.STATUS_PUBLISHED.equals(version.status())
                        ? "/api/app/version/download/" + version.id()
                        : null
        );
    }
}
