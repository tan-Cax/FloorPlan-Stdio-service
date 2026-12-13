package com.example.service.web;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

@Component
public class CookieService {

    private final String cookieName;
    private final Duration maxAge;
    private final boolean secure;
    private final String sameSite;

    public CookieService(
            @Value("${app.auth.cookie-name:FPS_SESSION}") String cookieName,
            @Value("${app.auth.session-days:7}") long sessionDays,
            @Value("${app.auth.cookie-secure:false}") boolean secure,
            @Value("${app.auth.cookie-same-site:Lax}") String sameSite
    ) {
        this.cookieName = cookieName;
        this.maxAge = Duration.ofDays(sessionDays);
        this.secure = secure;
        this.sameSite = sameSite;
    }

    public String getCookieName() {
        return cookieName;
    }

    public Duration getMaxAge() {
        return maxAge;
    }

    public ResponseCookie create(String token) {
        return ResponseCookie.from(cookieName, token)
                .httpOnly(true)
                .secure(secure)
                .path("/")
                .maxAge(maxAge)
                .sameSite(sameSite)
                .build();
    }

    public ResponseCookie clear() {
        return ResponseCookie.from(cookieName, "")
                .httpOnly(true)
                .secure(secure)
                .path("/")
                .maxAge(Duration.ZERO)
                .sameSite(sameSite)
                .build();
    }

    public String readToken(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (cookieName.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }
}
