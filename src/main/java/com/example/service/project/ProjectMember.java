package com.example.service.project;

public record ProjectMember(
        String projectId,
        long userId,
        String role,
        long createdAt,
        long updatedAt
) {
}
