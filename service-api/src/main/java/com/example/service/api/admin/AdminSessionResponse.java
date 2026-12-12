package com.example.service.api.admin;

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
