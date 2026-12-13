package com.example.service.auth;

import com.example.service.auth.dto.UserResponse;

public record AuthResult(UserResponse user, String token, long expiresAt) {
}
