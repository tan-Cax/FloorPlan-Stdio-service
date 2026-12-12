package com.example.service.domain.entity;

public record User(
        long id,
        String email,
        String passwordHash,
        String nickname,
        String role,
        int status,
        Long lastLoginAt,
        long createdAt,
        long updatedAt
) {
}
