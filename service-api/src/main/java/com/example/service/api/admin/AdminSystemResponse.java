package com.example.service.api.admin;

public record AdminSystemResponse(
        String javaVersion,
        String osName,
        String osArch,
        int availableProcessors,
        String dbUrl,
        long totalUsers,
        long totalSessions,
        long activeSessions,
        long uptimeMs,
        long usedMemoryBytes,
        long maxMemoryBytes,
        String serverTime
) {
}
