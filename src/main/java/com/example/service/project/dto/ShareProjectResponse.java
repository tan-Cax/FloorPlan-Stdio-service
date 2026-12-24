package com.example.service.project.dto;

import tools.jackson.databind.JsonNode;

import java.util.List;

public record ShareProjectResponse(
        String name,
        String ownerNickname,
        JsonNode roomSummary,
        String glbUrl,
        String thumbnailUrl,
        Long expiresAt,
        int accessCount,
        List<ShareSchemeResponse> schemes
) {
    public ShareProjectResponse(
            String name,
            String ownerNickname,
            JsonNode roomSummary,
            String glbUrl,
            String thumbnailUrl,
            Long expiresAt,
            int accessCount
    ) {
        this(name, ownerNickname, roomSummary, glbUrl, thumbnailUrl, expiresAt, accessCount, List.of());
    }
}
