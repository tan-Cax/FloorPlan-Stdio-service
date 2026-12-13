package com.example.service.project;

import org.springframework.web.multipart.MultipartFile;

public record ProjectSyncCommand(
        String clientProjectId,
        String name,
        int revision,
        Integer planWidth,
        Integer planHeight,
        MultipartFile plan,
        MultipartFile thumbnail
) {
}
