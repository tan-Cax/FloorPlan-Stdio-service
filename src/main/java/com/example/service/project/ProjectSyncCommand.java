package com.example.service.project;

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
        Long renderUpdatedAt
) {
    public ProjectSyncCommand(
            String clientProjectId,
            String name,
            int revision,
            Integer planWidth,
            Integer planHeight,
            MultipartFile plan,
            MultipartFile thumbnail
    ) {
        this(clientProjectId, name, revision, planWidth, planHeight, plan, thumbnail, null, null, null);
    }
}
