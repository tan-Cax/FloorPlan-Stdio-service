package com.example.service.auth.dto;

public record AuthResponse(UserResponse user, long expiresAt) {
}
