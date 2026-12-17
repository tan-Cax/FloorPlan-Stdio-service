package com.example.service.project.dto;

public record ProjectShareStatus(
        boolean active,
        Long expiresAt,
        Long createdAt,
        Long revokedAt,
        int accessCount
) {
    public static ProjectShareStatus empty() {
        return new ProjectShareStatus(false, null, null, null, 0);
    }
}
