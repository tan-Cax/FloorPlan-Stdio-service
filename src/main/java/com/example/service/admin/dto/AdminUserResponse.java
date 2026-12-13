package com.example.service.admin.dto;

public record AdminUserResponse(
        long id,
        String email,
        String nickname,
        String role,
        int status,
        boolean locked,
        Long lockedUntil,
        int failedLoginCount,
        long createdAt,
        Long lastLoginAt
) {
}
