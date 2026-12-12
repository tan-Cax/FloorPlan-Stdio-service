package com.example.service.web;

import com.example.service.api.admin.AdminPrincipal;
import com.example.service.api.auth.AuthUseCase;
import com.example.service.common.ApiException;
import com.example.service.common.ApiResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;

@Component
public class AdminAuthInterceptor implements HandlerInterceptor {

    public static final String ADMIN_ATTRIBUTE = "adminUser";

    private final CookieService cookies;
    private final AuthUseCase authUseCase;
    private final ObjectMapper objectMapper;

    public AdminAuthInterceptor(
            CookieService cookies,
            AuthUseCase authUseCase,
            ObjectMapper objectMapper
    ) {
        this.cookies = cookies;
        this.authUseCase = authUseCase;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean preHandle(
            HttpServletRequest request,
            HttpServletResponse response,
            Object handler
    ) throws Exception {
        try {
            AdminPrincipal admin = authUseCase.requireAdmin(cookies.readToken(request));
            request.setAttribute(ADMIN_ATTRIBUTE, admin);
            return true;
        } catch (ApiException ex) {
            response.setStatus(ex.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getWriter(), ApiResponse.error(ex.getMessage()));
            return false;
        }
    }
}
