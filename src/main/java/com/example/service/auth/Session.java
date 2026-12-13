package com.example.service.auth;

public record Session(
        long id,
        String tokenHash,
        long userId,
        long createdAt,
        long expiresAt,
        Long lastSeenAt,
        Long revokedAt,
        String userAgent,
        String ip
) {
}
