package com.example.service.web;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseCookie;
import org.springframework.mock.web.MockHttpServletRequest;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;

class CookieServiceTest {

    private final CookieService cookies = new CookieService("FPS_SESSION", 7, false, "Lax");

    @Test
    void exposesConfiguredNameAndMaxAge() {
        assertThat(cookies.getCookieName()).isEqualTo("FPS_SESSION");
        assertThat(cookies.getMaxAge()).isEqualTo(Duration.ofDays(7));
    }

    @Test
    void createProducesHttpOnlySessionCookie() {
        ResponseCookie cookie = cookies.create("token-value");

        assertThat(cookie.getName()).isEqualTo("FPS_SESSION");
        assertThat(cookie.getValue()).isEqualTo("token-value");
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.isSecure()).isFalse();
        assertThat(cookie.getPath()).isEqualTo("/");
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ofDays(7));
        assertThat(cookie.getSameSite()).isEqualTo("Lax");
    }

    @Test
    void createMarksCookieSecureWhenConfigured() {
        CookieService secureCookies = new CookieService("FPS_SESSION", 7, true, "Strict");

        ResponseCookie cookie = secureCookies.create("token-value");

        assertThat(cookie.isSecure()).isTrue();
        assertThat(cookie.getSameSite()).isEqualTo("Strict");
    }

    @Test
    void clearExpiresCookieImmediately() {
        ResponseCookie cookie = cookies.clear();

        assertThat(cookie.getName()).isEqualTo("FPS_SESSION");
        assertThat(cookie.getValue()).isEmpty();
        assertThat(cookie.isHttpOnly()).isTrue();
        assertThat(cookie.getMaxAge()).isEqualTo(Duration.ZERO);
        assertThat(cookie.getPath()).isEqualTo("/");
    }

    @Test
    void readTokenReturnsMatchingCookieValue() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(
                new Cookie("OTHER", "ignored"),
                new Cookie("FPS_SESSION", "the-token")
        );

        assertThat(cookies.readToken(request)).isEqualTo("the-token");
    }

    @Test
    void readTokenReturnsNullWhenCookiesAreMissing() {
        MockHttpServletRequest request = new MockHttpServletRequest();

        assertThat(cookies.readToken(request)).isNull();
    }

    @Test
    void readTokenReturnsNullWhenOnlyUnknownCookiesExist() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setCookies(new Cookie("OTHER", "ignored"));

        assertThat(cookies.readToken(request)).isNull();
    }
}
