package com.example.service.appversion;

public record AppVersion(
        long id,
        String platform,
        int versionCode,
        String versionName,
        String fileName,
        String storagePath,
        String contentType,
        long sizeBytes,
        String sha256,
        String releaseNotes,
        boolean forceUpdate,
        int minSupportedVersion,
        String status,
        long createdAt,
        Long publishedAt
) {
    public static final String STATUS_DRAFT = "DRAFT";
    public static final String STATUS_PUBLISHED = "PUBLISHED";
    public static final String STATUS_OFFLINE = "OFFLINE";
}
