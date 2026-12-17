package com.example.service.project.dto;

import tools.jackson.databind.JsonNode;

public record ShareProjectResponse(
        String name,
        String ownerNickname,
        JsonNode roomSummary,
        String glbUrl,
        String thumbnailUrl,
        Long expiresAt,
        int accessCount
) {
}
