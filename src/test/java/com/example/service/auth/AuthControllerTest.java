package com.example.service.auth;

import com.example.service.auth.AuthResult;
import com.example.service.auth.AuthUseCase;
import com.example.service.auth.dto.LoginRequest;
import com.example.service.auth.dto.RegisterRequest;
import com.example.service.auth.dto.UserResponse;
import com.example.service.common.ApiResponse;
import com.example.service.web.CookieService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AuthControllerTest {

    private AuthUseCase authUseCase;
    private AuthController controller;

    @BeforeEach
    void setUp() {
        authUseCase = mock(AuthUseCase.class);
        controller = new AuthController(authUseCase, new CookieService("FPS_SESSION", 7, false, "Lax"));
    }

    @Test
    void registerReturnsCreatedAndSetsSessionCookie() {
        RegisterRequest request = new RegisterRequest("alice@example.com", "password123", "Alice");
        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        MockHttpServletResponse httpResponse = new MockHttpServletResponse();
        httpRequest.setRemoteAddr("10.0.0.1");
        httpRequest.addHeader(HttpHeaders.USER_AGENT, "JUnit-Agent");
        httpRequest.addHeader("X-Forwarded-For", "203.0.113.7, 10.0.0.1");
        AuthResult result = new AuthResult(
                new UserResponse(1L, "alice@example.com", "Alice", "USER"),
                "raw-token",
                1_800_000_000_000L
        );
        when(authUseCase.register(request, "JUnit-Agent", "203.0.113.7")).thenReturn(result);

        ResponseEntity<ApiResponse<com.example.service.auth.dto.AuthResponse>> response =
                controller.register(request, httpRequest, httpResponse);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().success()).isTrue();
        assertThat(response.getBody().message()).isEqualTo("注册成功");
        assertThat(response.getBody().data().user().email()).isEqualTo("alice@example.com");
        assertThat(httpResponse.getHeader(HttpHeaders.SET_COOKIE))
                .contains("FPS_SESSION=raw-token")
                .contains("HttpOnly")
                .contains("Path=/");
    }

    @Test
    void loginReturnsOkAndUsesRemoteAddressWhenNoForwardedHeader() {
        LoginRequest request = new LoginRequest("alice@example.com", "password123");
        MockHttpServletRequest httpRequest = new MockHttpServletRequest();
        MockHttpServletResponse httpResponse = new MockHttpServletResponse();
        httpRequest.setRemoteAddr("127.0.0.1");
        httpRequest.addHeader(HttpHeaders.USER_AGENT, "JUnit-Agent");
        when(authUseCase.login(request, "JUnit-Agent", "127.0.0.1"))
                .thenReturn(new AuthResult(
                        new UserResponse(1L, "alice@example.com", "Alice", "USER"),
                        "raw-token",
                        1_800_000_000_000L
                ));

        ResponseEntity<ApiResponse<com.example.service.auth.dto.AuthResponse>> response =
                controller.login(request, httpRequest, httpResponse);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(response.getBody().message()).isEqualTo("登录成功");
        assertThat(httpResponse.getHeader(HttpHeaders.SET_COOKIE)).contains("FPS_SESSION=raw-token");
    }

    @Test
    void meReadsTokenFromCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new jakarta.servlet.http.Cookie("FPS_SESSION", "raw-token"));
        when(authUseCase.me("raw-token"))
                .thenReturn(new UserResponse(1L, "alice@example.com", "Alice", "USER"));

        ApiResponse<UserResponse> response = controller.me(request);

        assertThat(response.success()).isTrue();
        assertThat(response.data().nickname()).isEqualTo("Alice");
        verify(authUseCase).me("raw-token");
    }

    @Test
    void logoutRevokesTokenAndClearsCookie() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        request.setCookies(new jakarta.servlet.http.Cookie("FPS_SESSION", "raw-token"));

        ResponseEntity<ApiResponse<Void>> result = controller.logout(request, response);

        assertThat(result.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(result.getBody().message()).isEqualTo("已退出登录");
        verify(authUseCase).logout("raw-token");
        assertThat(response.getHeader(HttpHeaders.SET_COOKIE))
                .contains("FPS_SESSION=")
                .contains("Max-Age=0");
    }

    @Test
    void mePassesNullTokenWhenCookieIsAbsent() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        when(authUseCase.me(null))
                .thenReturn(new UserResponse(1L, "alice@example.com", "Alice", "USER"));

        controller.me(request);

        verify(authUseCase).me(null);
    }

    @Test
    void logoutPassesNullTokenWhenCookieIsAbsent() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        controller.logout(request, response);

        verify(authUseCase).logout(eq(null));
    }
}
