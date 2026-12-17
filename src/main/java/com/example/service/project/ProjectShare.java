package com.example.service.project;

public record ProjectShare(
        long id,
        String projectId,
        String tokenHash,
        Long expiresAt,
        Long revokedAt,
        int accessCount,
        long createdBy,
        long createdAt
) {
    public boolean isActive(long now) {
        return revokedAt == null && (expiresAt == null || expiresAt > now);
    }
}
