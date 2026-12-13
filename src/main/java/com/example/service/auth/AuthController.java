package com.example.service.auth;

import com.example.service.auth.dto.AuthResponse;
import com.example.service.auth.AuthResult;
import com.example.service.auth.AuthUseCase;
import com.example.service.auth.dto.LoginRequest;
import com.example.service.auth.dto.RegisterRequest;
import com.example.service.auth.dto.UserResponse;
import com.example.service.common.ApiResponse;
import com.example.service.web.CookieService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthUseCase authUseCase;
    private final CookieService cookies;

    public AuthController(AuthUseCase authUseCase, CookieService cookies) {
        this.authUseCase = authUseCase;
        this.cookies = cookies;
    }

    @PostMapping("/register")
    public ResponseEntity<ApiResponse<AuthResponse>> register(
            @Valid @RequestBody RegisterRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthResult result = authUseCase.register(
                request,
                httpRequest.getHeader(HttpHeaders.USER_AGENT),
                clientIp(httpRequest)
        );
        setSessionCookie(httpResponse, result.token());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.ok("注册成功", new AuthResponse(result.user(), result.expiresAt())));
    }

    @PostMapping("/login")
    public ResponseEntity<ApiResponse<AuthResponse>> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest httpRequest,
            HttpServletResponse httpResponse
    ) {
        AuthResult result = authUseCase.login(
                request,
                httpRequest.getHeader(HttpHeaders.USER_AGENT),
                clientIp(httpRequest)
        );
        setSessionCookie(httpResponse, result.token());
        return ResponseEntity.ok(
                ApiResponse.ok("登录成功", new AuthResponse(result.user(), result.expiresAt()))
        );
    }

    @GetMapping("/me")
    public ApiResponse<UserResponse> me(HttpServletRequest request) {
        return ApiResponse.ok(authUseCase.me(cookies.readToken(request)));
    }

    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(
            HttpServletRequest request,
            HttpServletResponse response
    ) {
        authUseCase.logout(cookies.readToken(request));
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.clear().toString());
        return ResponseEntity.ok(ApiResponse.ok("已退出登录", null));
    }

    private void setSessionCookie(HttpServletResponse response, String token) {
        response.addHeader(HttpHeaders.SET_COOKIE, cookies.create(token).toString());
    }

    private String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }
}
