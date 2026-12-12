package com.example.service.api.auth;

import com.example.service.api.admin.AdminPrincipal;

public interface AuthUseCase {

    AuthResult register(RegisterRequest request, String userAgent, String ip);

    AuthResult login(LoginRequest request, String userAgent, String ip);

    UserResponse me(String token);

    AdminPrincipal requireAdmin(String token);

    void logout(String token);
}
