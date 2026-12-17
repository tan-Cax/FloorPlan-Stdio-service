package com.example.service.project;

public record RemoteProjectResponse(
        String id,
        String clientProjectId,
        String name,
        String status,
        String planUrl,
        String thumbnailUrl,
        String finalGlbUrl,
        Integer planWidth,
        Integer planHeight,
        int revision,
        long createdAt,
        long updatedAt,
        Long publishedAt,
        String renderHash,
        Long renderUpdatedAt,
        String role
) {
    public RemoteProjectResponse(
            String id,
            String clientProjectId,
            String name,
            String status,
            String planUrl,
            String thumbnailUrl,
            String finalGlbUrl,
            Integer planWidth,
            Integer planHeight,
            int revision,
            long createdAt,
            long updatedAt,
            Long publishedAt,
            String renderHash,
            Long renderUpdatedAt
    ) {
        this(id, clientProjectId, name, status, planUrl, thumbnailUrl, finalGlbUrl,
                planWidth, planHeight, revision, createdAt, updatedAt, publishedAt,
                renderHash, renderUpdatedAt, null);
    }

    public RemoteProjectResponse(
            String id,
            String clientProjectId,
            String name,
            String status,
            String planUrl,
            String thumbnailUrl,
            String finalGlbUrl,
            Integer planWidth,
            Integer planHeight,
            int revision,
            long createdAt,
            long updatedAt,
            Long publishedAt
    ) {
        this(id, clientProjectId, name, status, planUrl, thumbnailUrl, finalGlbUrl,
                planWidth, planHeight, revision, createdAt, updatedAt, publishedAt,
                null, null, null);
    }
}
