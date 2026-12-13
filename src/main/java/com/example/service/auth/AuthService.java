package com.example.service.auth;

import com.example.service.admin.AdminPrincipal;
import com.example.service.auth.AuthResult;
import com.example.service.auth.AuthUseCase;
import com.example.service.auth.dto.LoginRequest;
import com.example.service.auth.dto.RegisterRequest;
import com.example.service.auth.dto.UserResponse;
import com.example.service.common.ApiException;
import com.example.service.auth.Session;
import com.example.service.auth.User;
import com.example.service.auth.SessionRepository;
import com.example.service.auth.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Locale;

@Service
public class AuthService implements AuthUseCase {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final UserRepository users;
    private final SessionRepository sessions;
    private final PasswordEncoder passwordEncoder;
    private final Duration sessionMaxAge;
    private final long loginWindowMillis;
    private final int maxLoginFailures;
    private final long lockHours;
    private final long lockMillis;

    public AuthService(
            UserRepository users,
            SessionRepository sessions,
            PasswordEncoder passwordEncoder,
            @Value("${app.auth.session-days:7}") long sessionDays,
            @Value("${app.auth.login-window-minutes:20}") long loginWindowMinutes,
            @Value("${app.auth.login-max-failures:5}") int maxLoginFailures,
            @Value("${app.auth.lock-hours:12}") long lockHours
    ) {
        this.users = users;
        this.sessions = sessions;
        this.passwordEncoder = passwordEncoder;
        this.sessionMaxAge = Duration.ofDays(sessionDays);
        this.loginWindowMillis = Duration.ofMinutes(Math.max(1, loginWindowMinutes)).toMillis();
        this.maxLoginFailures = Math.max(1, maxLoginFailures);
        this.lockHours = Math.max(1, lockHours);
        this.lockMillis = Duration.ofHours(this.lockHours).toMillis();
    }

    @Override
    @Transactional
    public AuthResult register(RegisterRequest request, String userAgent, String ip) {
        String email = normalizeEmail(request.email());
        String nickname = request.nickname().trim();
        validatePasswordBytes(request.password());

        if (users.existsByEmail(email)) {
            throw ApiException.conflict("邮箱已注册");
        }

        long now = System.currentTimeMillis();
        long userId;
        try {
            userId = users.insert(
                    email,
                    passwordEncoder.encode(request.password()),
                    nickname,
                    now,
                    "USER"
            );
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("邮箱已注册");
        }

        log.info("[Auth] register userId={} email={} ip={}", userId, email, ip);
        return createSession(userId, email, nickname, "USER", userAgent, ip);
    }

    @Override
    public AuthResult login(LoginRequest request, String userAgent, String ip) {
        String email = normalizeEmail(request.email());
        validatePasswordBytes(request.password());
        User user = users.findByEmail(email)
                .orElseThrow(() -> ApiException.unauthorized("邮箱或密码错误"));

        long now = System.currentTimeMillis();
        if (user.lockedUntil() != null && user.lockedUntil() > now) {
            log.warn("[Auth] login-rejected-locked userId={} email={} lockedUntil={} ip={}",
                    user.id(), email, user.lockedUntil(), ip);
            throw ApiException.locked("账号已锁定，请联系管理员解锁或稍后再试");
        }

        if (!passwordEncoder.matches(request.password(), user.passwordHash())) {
            UserRepository.LoginFailureState failure = users.recordLoginFailure(
                    user.id(),
                    now,
                    loginWindowMillis,
                    maxLoginFailures,
                    lockMillis
            ).orElse(null);

            if (failure != null && failure.isLockedAt(now)) {
                log.warn("[Auth] account-locked userId={} email={} until={} ip={}",
                        user.id(), email, failure.lockedUntil(), ip);
                throw ApiException.locked(lockMessage());
            }

            log.warn("[Auth] login-failed userId={} email={} count={} ip={}",
                    user.id(), email, failure == null ? 0 : failure.failedCount(), ip);
            throw ApiException.unauthorized("邮箱或密码错误");
        }
        if (user.status() != 1) {
            log.warn("[Auth] login-disabled userId={} email={} ip={}", user.id(), email, ip);
            throw ApiException.forbidden("账号已被禁用");
        }

        users.recordLoginSuccess(user.id(), now);
        log.info("[Auth] login userId={} email={} ip={}", user.id(), email, ip);

        return createSession(user.id(), user.email(), user.nickname(), user.role(), userAgent, ip);
    }

    @Override
    public UserResponse me(String token) {
        Session session = requireActiveSession(token);
        User user = users.findById(session.userId())
                .orElseThrow(() -> ApiException.unauthorized("用户不存在"));
        if (user.status() != 1) {
            throw ApiException.unauthorized("账号已被禁用");
        }
        return new UserResponse(user.id(), user.email(), user.nickname(), user.role());
    }

    @Override
    public AdminPrincipal requireAdmin(String token) {
        Session session = requireActiveSession(token);
        User user = users.findById(session.userId())
                .orElseThrow(() -> ApiException.unauthorized("用户不存在"));
        if (user.status() != 1) {
            throw ApiException.unauthorized("账号已被禁用");
        }
        if (!"ADMIN".equals(user.role())) {
            throw ApiException.forbidden("需要管理员权限");
        }
        return new AdminPrincipal(user.id(), user.email(), user.nickname(), user.role());
    }

    @Override
    public void logout(String token) {
        if (token == null || token.isBlank()) {
            return;
        }
        sessions.revoke(hashToken(token), System.currentTimeMillis());
        log.info("[Auth] logout");
    }

    private AuthResult createSession(long userId, String email, String nickname, String role,
                                     String userAgent, String ip) {
        long now = System.currentTimeMillis();
        long expiresAt = now + sessionMaxAge.toMillis();
        String token = newToken();

        sessions.deleteExpired(now);
        sessions.insert(hashToken(token), userId, now, expiresAt, userAgent, ip);

        return new AuthResult(new UserResponse(userId, email, nickname, role), token, expiresAt);
    }

    private Session requireActiveSession(String token) {
        if (token == null || token.isBlank()) {
            throw ApiException.unauthorized("未登录");
        }

        long now = System.currentTimeMillis();
        Session session = sessions.findActive(hashToken(token), now)
                .orElseThrow(() -> ApiException.unauthorized("登录已过期，请重新登录"));

        sessions.touch(session.id(), now);
        return session;
    }

    private void validatePasswordBytes(String password) {
        // BCrypt 的输入上限是 72 字节，中文密码按 UTF-8 可能超过。
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw ApiException.badRequest("密码过长（UTF-8 最多 72 字节）");
        }
    }

    private String lockMessage() {
        return "连续 " + maxLoginFailures + " 次密码错误，账号已锁定 "
                + lockHours + " 小时，请联系管理员解锁";
    }

    private String newToken() {
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String hashToken(String token) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("当前 JDK 不支持 SHA-256", ex);
        }
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase(Locale.ROOT);
    }
}
