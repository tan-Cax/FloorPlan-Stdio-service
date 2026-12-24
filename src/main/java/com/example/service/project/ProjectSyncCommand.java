package com.example.service.project;

import jakarta.validation.constraints.Size;
import org.springframework.web.multipart.MultipartFile;

public record ProjectSyncCommand(
        String clientProjectId,
        String name,
        int revision,
        Integer planWidth,
        Integer planHeight,
        MultipartFile plan,
        MultipartFile thumbnail,
        MultipartFile finalGlb,
        String renderHash,
        Long renderUpdatedAt,
        String roomSummaryJson,
        String schemeId,
        String schemeName,
        String schemeDescription
) {
    public ProjectSyncCommand(
            String clientProjectId,
            String name,
            int revision,
            Integer planWidth,
            Integer planHeight,
            MultipartFile plan,
            MultipartFile thumbnail,
            MultipartFile finalGlb,
            String renderHash,
            Long renderUpdatedAt,
            String roomSummaryJson
    ) {
        this(clientProjectId, name, revision, planWidth, planHeight, plan, thumbnail,
                finalGlb, renderHash, renderUpdatedAt, roomSummaryJson, null, null, null);
    }

    public ProjectSyncCommand(
            String clientProjectId,
            String name,
            int revision,
            Integer planWidth,
            Integer planHeight,
            MultipartFile plan,
            MultipartFile thumbnail,
            MultipartFile finalGlb,
            String renderHash,
            Long renderUpdatedAt
    ) {
        this(clientProjectId, name, revision, planWidth, planHeight, plan, thumbnail,
                finalGlb, renderHash, renderUpdatedAt, null, null, null, null);
    }

    public ProjectSyncCommand(
            String clientProjectId,
            String name,
            int revision,
            Integer planWidth,
            Integer planHeight,
            MultipartFile plan,
            MultipartFile thumbnail
    ) {
        this(clientProjectId, name, revision, planWidth, planHeight, plan, thumbnail,
                null, null, null, null, null, null, null);
    }
}
