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
        String renderHash,
        Long renderUpdatedAt,
        int revision,
        long createdAt,
        long updatedAt,
        Long publishedAt
) {
    public Project(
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
        this(
                id, ownerUserId, clientProjectId, name, status, planFile, planContentType,
                planWidth, planHeight, thumbnailFile, finalGlbFile, roomSummaryJson,
                null, null, revision, createdAt, updatedAt, publishedAt
        );
    }
}
