package com.example.service.api.auth;

public record UserResponse(long id, String email, String nickname, String role) {
}
