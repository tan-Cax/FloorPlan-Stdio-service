package com.example.service.api.admin;

public record AdminUserResponse(
        long id,
        String email,
        String nickname,
        String role,
        int status,
        long createdAt,
        Long lastLoginAt
) {
}
