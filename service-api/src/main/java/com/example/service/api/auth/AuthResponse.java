package com.example.service.api.auth;

public record AuthResponse(UserResponse user, long expiresAt) {
}
