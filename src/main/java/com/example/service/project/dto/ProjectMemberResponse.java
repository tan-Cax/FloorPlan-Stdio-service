package com.example.service.project.dto;

public record ProjectMemberResponse(
        long userId,
        String email,
        String nickname,
        String role,
        long createdAt
) {
}
