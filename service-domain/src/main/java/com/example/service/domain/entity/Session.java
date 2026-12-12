package com.example.service.domain.entity;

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
