package com.example.service.auth;

import com.example.service.admin.AdminPrincipal;
import com.example.service.auth.dto.LoginRequest;
import com.example.service.auth.dto.RegisterRequest;
import com.example.service.auth.dto.UserResponse;

public interface AuthUseCase {

    AuthResult register(RegisterRequest request, String userAgent, String ip);

    AuthResult login(LoginRequest request, String userAgent, String ip);

    UserResponse me(String token);

    AdminPrincipal requireAdmin(String token);

    void logout(String token);
}
