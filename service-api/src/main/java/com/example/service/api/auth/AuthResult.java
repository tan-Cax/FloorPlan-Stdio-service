package com.example.service.api.auth;

public record AuthResult(UserResponse user, String token, long expiresAt) {
}
