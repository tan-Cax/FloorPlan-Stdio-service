package com.example.service.admin.dto;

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
