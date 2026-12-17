package com.example.service.project.dto;

public record ProjectShareResponse(
        String token,
        String sharePath,
        Long expiresAt,
        long createdAt,
        Integer expiresInHours
) {
}
