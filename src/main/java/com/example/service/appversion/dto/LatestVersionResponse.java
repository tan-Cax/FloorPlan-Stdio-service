package com.example.service.appversion.dto;

public record LatestVersionResponse(
        String platform,
        int currentVersionCode,
        boolean hasUpdate,
        boolean forceUpdate,
        LatestRelease latest
) {
    public record LatestRelease(
            long id,
            int versionCode,
            String versionName,
            long sizeBytes,
            String sha256,
            String releaseNotes,
            boolean forceUpdate,
            int minSupportedVersion,
            String downloadUrl,
            Long publishedAt
    ) {
    }

    public static LatestVersionResponse none(String platform, int currentVersionCode) {
        return new LatestVersionResponse(platform, currentVersionCode, false, false, null);
    }
}
