package com.example.service.project.dto;

import tools.jackson.databind.JsonNode;

public record ShareSchemeResponse(
        String schemeId,
        String name,
        String description,
        JsonNode roomSummary,
        String glbUrl,
        String thumbnailUrl,
        Long publishedAt,
        boolean current
) {
}
