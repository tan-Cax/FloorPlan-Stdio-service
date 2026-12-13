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
        Long publishedAt
) {
}
