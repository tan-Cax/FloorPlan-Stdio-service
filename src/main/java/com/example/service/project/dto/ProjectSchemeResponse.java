package com.example.service.project.dto;

public record ProjectSchemeResponse(
        String schemeId,
        String name,
        String description,
        int revision,
        String finalGlbUrl,
        String renderHash,
        Long renderUpdatedAt,
        Long publishedAt,
        boolean current
) {
}
