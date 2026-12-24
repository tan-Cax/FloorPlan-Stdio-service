package com.example.service.project;

public record ProjectScheme(
        long id,
        String projectId,
        String clientSchemeId,
        String name,
        String description,
        int revision,
        String finalGlbFile,
        String renderHash,
        Long renderUpdatedAt,
        String roomSummaryJson,
        String status,
        Long publishedAt,
        long createdAt,
        long updatedAt
) {
}
