package com.example.service.api.admin;

public record AdminOverviewResponse(
        long totalUsers,
        long activeUsers,
        long disabledUsers,
        long adminUsers,
        long activeSessions,
        long uptimeMs,
        String serverTime
) {
}
