package com.example.service.web;

import com.example.service.admin.AdminPrincipal;
import com.example.service.auth.AuthUseCase;
import com.example.service.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class AdminAuthInterceptorTest {

    private AuthUseCase authUseCase;
    private AdminAuthInterceptor interceptor;

    @BeforeEach
    void setUp() {
        authUseCase = mock(AuthUseCase.class);
        CookieService cookies = new CookieService("FPS_SESSION", 7, false, "Lax");
        interceptor = new AdminAuthInterceptor(cookies, authUseCase, new ObjectMapper());
    }

    @Test
    void allowsAdminRequestAndStoresPrincipalOnRequest() throws Exception {
        AdminPrincipal admin = new AdminPrincipal(1L, "admin@example.com", "管理员", "ADMIN");
        MockHttpServletRequest request = requestWithToken("raw-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(authUseCase.requireAdmin("raw-token")).thenReturn(admin);

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertThat(allowed).isTrue();
        assertThat(request.getAttribute(AdminAuthInterceptor.ADMIN_ATTRIBUTE)).isEqualTo(admin);
        assertThat(response.getStatus()).isEqualTo(200);
    }

    @Test
    void rejectsRequestWhenNotLoggedIn() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(authUseCase.requireAdmin(null))
                .thenThrow(ApiException.unauthorized("未登录"));

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertThat(allowed).isFalse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentType()).contains("application/json");
        assertThat(response.getContentAsString()).contains("\"success\":false");
        assertThat(response.getContentAsString()).contains("未登录");
    }

    @Test
    void rejectsNormalUserWithForbiddenStatus() throws Exception {
        MockHttpServletRequest request = requestWithToken("raw-token");
        MockHttpServletResponse response = new MockHttpServletResponse();
        when(authUseCase.requireAdmin("raw-token"))
                .thenThrow(ApiException.forbidden("需要管理员权限"));

        boolean allowed = interceptor.preHandle(request, response, new Object());

        assertThat(allowed).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
        assertThat(response.getContentAsString()).contains("需要管理员权限");
    }

    private static MockHttpServletRequest requestWithToken(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new jakarta.servlet.http.Cookie("FPS_SESSION", token));
        return request;
    }
}
