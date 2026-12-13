package com.example.service.admin.dto;

public record AdminSessionResponse(
        long id,
        long userId,
        String email,
        String nickname,
        long createdAt,
        long expiresAt,
        Long lastSeenAt,
        String ip,
        String userAgent
) {
}
