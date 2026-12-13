package com.example.service.project;

public record Project(
        String id,
        long ownerUserId,
        String clientProjectId,
        String name,
        String status,
        String planFile,
        String planContentType,
        Integer planWidth,
        Integer planHeight,
        String thumbnailFile,
        String finalGlbFile,
        String roomSummaryJson,
        int revision,
        long createdAt,
        long updatedAt,
        Long publishedAt
) {
}
