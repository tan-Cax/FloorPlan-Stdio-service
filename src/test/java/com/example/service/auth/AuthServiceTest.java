package com.example.service.auth;

import com.example.service.admin.AdminPrincipal;
import com.example.service.auth.AuthResult;
import com.example.service.auth.dto.LoginRequest;
import com.example.service.auth.dto.RegisterRequest;
import com.example.service.auth.dto.UserResponse;
import com.example.service.common.ApiException;
import com.example.service.auth.Session;
import com.example.service.auth.User;
import com.example.service.auth.SessionRepository;
import com.example.service.auth.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final String RAW_TOKEN = "raw-token-value";

    @Mock
    private UserRepository users;

    @Mock
    private SessionRepository sessions;

    private PasswordEncoder passwordEncoder;
    private AuthService authService;

    @BeforeEach
    void setUp() {
        passwordEncoder = new PasswordEncoder() {
            @Override
            public String encode(CharSequence rawPassword) {
                return "encoded:" + rawPassword;
            }

            @Override
            public boolean matches(CharSequence rawPassword, String encodedPassword) {
                return encodedPassword.equals("encoded:" + rawPassword);
            }
        };
        authService = new AuthService(users, sessions, passwordEncoder, 7, 20, 5, 12);
    }

    @Test
    void registerNormalizesEmailAndCreatesSessionForUser() {
        when(users.existsByEmail("alice@example.com")).thenReturn(false);
        when(users.insert(
                eq("alice@example.com"),
                eq("encoded:password123"),
                eq("Alice"),
                anyLong(),
                eq("USER")
        )).thenReturn(42L);

        long before = System.currentTimeMillis();
        AuthResult result = authService.register(
                new RegisterRequest(" Alice@Example.COM ", "password123", " Alice "),
                "JUnit",
                "127.0.0.1"
        );

        assertThat(result.user()).isEqualTo(new UserResponse(42L, "alice@example.com", "Alice", "USER"));
        assertThat(result.token()).hasSize(43);
        assertThat(result.expiresAt()).isBetween(
                before + Duration.ofDays(7).toMillis(),
                System.currentTimeMillis() + Duration.ofDays(7).toMillis()
        );

        ArgumentCaptor<String> tokenHash = ArgumentCaptor.forClass(String.class);
        verify(sessions).insert(
                tokenHash.capture(),
                eq(42L),
                anyLong(),
                eq(result.expiresAt()),
                eq("JUnit"),
                eq("127.0.0.1")
        );
        assertThat(tokenHash.getValue())
                .hasSize(64)
                .isEqualTo(sha256(result.token()));
        verify(sessions).deleteExpired(anyLong());
    }

    @Test
    void registerRejectsExistingEmail() {
        when(users.existsByEmail("alice@example.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("alice@example.com", "password123", "Alice"),
                "JUnit",
                "127.0.0.1"
        ))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getMessage()).isEqualTo("邮箱已注册");
                });

        verify(users, never()).insert(anyString(), anyString(), anyString(), anyLong(), anyString());
        verifyNoInteractions(sessions);
    }

    @Test
    void registerTranslatesUniqueConstraintViolationToConflict() {
        when(users.existsByEmail("alice@example.com")).thenReturn(false);
        when(users.insert(anyString(), anyString(), anyString(), anyLong(), anyString()))
                .thenThrow(new DataIntegrityViolationException("UNIQUE constraint failed"));

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("alice@example.com", "password123", "Alice"),
                "JUnit",
                "127.0.0.1"
        ))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(ex.getMessage()).isEqualTo("邮箱已注册");
                });
    }

    @Test
    void registerRejectsPasswordLongerThanBcryptLimitInUtf8Bytes() {
        String password = "密".repeat(25);

        assertThatThrownBy(() -> authService.register(
                new RegisterRequest("alice@example.com", password, "Alice"),
                "JUnit",
                "127.0.0.1"
        ))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).contains("72");
                });

        verifyNoInteractions(users, sessions);
    }

    @Test
    void loginRejectsUnknownEmail() {
        when(users.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("nobody@example.com", "password123"),
                "JUnit",
                "127.0.0.1"
        ))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("邮箱或密码错误");
                });
    }

    @Test
    void loginRejectsWrongPasswordAndRecordsFailure() {
        when(users.findByEmail("alice@example.com")).thenReturn(Optional.of(user(1)));
        when(users.recordLoginFailure(
                eq(1L),
                anyLong(),
                eq(Duration.ofMinutes(20).toMillis()),
                eq(5),
                eq(Duration.ofHours(12).toMillis())
        )).thenReturn(Optional.of(
                new UserRepository.LoginFailureState(1, 1_000L, null)
        ));

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("alice@example.com", "wrong-password"),
                "JUnit",
                "127.0.0.1"
        ))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("邮箱或密码错误");
                });

        verify(users, never()).recordLoginSuccess(anyLong(), anyLong());
        verify(users, never()).touchLastLogin(anyLong(), anyLong());
        verifyNoInteractions(sessions);
    }

    @Test
    void loginLocksAccountAfterFifthFailure() {
        when(users.findByEmail("alice@example.com")).thenReturn(Optional.of(user(1)));
        long lockedUntil = System.currentTimeMillis() + Duration.ofHours(12).toMillis();
        when(users.recordLoginFailure(
                eq(1L),
                anyLong(),
                eq(Duration.ofMinutes(20).toMillis()),
                eq(5),
                eq(Duration.ofHours(12).toMillis())
        )).thenReturn(Optional.of(
                new UserRepository.LoginFailureState(5, 1_000L, lockedUntil)
        ));

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("alice@example.com", "wrong-password"),
                "JUnit",
                "127.0.0.1"
        ))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.LOCKED);
                    assertThat(ex.getMessage())
                            .contains("连续 5 次密码错误")
                            .contains("12 小时");
                });

        verify(users, never()).recordLoginSuccess(anyLong(), anyLong());
        verifyNoInteractions(sessions);
    }

    @Test
    void loginRejectsLockedAccountBeforeCheckingPassword() {
        User locked = new User(
                1L, "alice@example.com", "encoded:password123", "Alice",
                "USER", 1, null, 1_000L, 1_000L, 5, 900L,
                System.currentTimeMillis() + Duration.ofHours(1).toMillis()
        );
        when(users.findByEmail("alice@example.com")).thenReturn(Optional.of(locked));

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("alice@example.com", "password123"),
                "JUnit",
                "127.0.0.1"
        ))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.LOCKED);
                    assertThat(ex.getMessage()).contains("账号已锁定");
                });

        verify(users, never()).recordLoginFailure(
                anyLong(), anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyInt(), anyLong()
        );
        verify(users, never()).recordLoginSuccess(anyLong(), anyLong());
        verifyNoInteractions(sessions);
    }

    @Test
    void loginRejectsDisabledUser() {
        User disabled = new User(
                1L, "alice@example.com", "encoded:password123", "Alice",
                "USER", 0, null, 1_000L, 1_000L
        );
        when(users.findByEmail("alice@example.com")).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> authService.login(
                new LoginRequest("alice@example.com", "password123"),
                "JUnit",
                "127.0.0.1"
        ))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getMessage()).isEqualTo("账号已被禁用");
                });

        verify(users, never()).touchLastLogin(anyLong(), anyLong());
        verifyNoInteractions(sessions);
    }

    @Test
    void loginNormalizesEmailTouchesUserAndCreatesSession() {
        User user = user(1);
        when(users.findByEmail("alice@example.com")).thenReturn(Optional.of(user));

        AuthResult result = authService.login(
                new LoginRequest(" ALICE@EXAMPLE.COM ", "password123"),
                "JUnit",
                "10.0.0.1"
        );

        assertThat(result.user()).isEqualTo(new UserResponse(1L, "alice@example.com", "Alice", "USER"));
        assertThat(result.token()).hasSize(43);
        verify(users).recordLoginSuccess(eq(1L), anyLong());
        verify(users, never()).recordLoginFailure(
                anyLong(), anyLong(), anyLong(), org.mockito.ArgumentMatchers.anyInt(), anyLong()
        );

        ArgumentCaptor<String> tokenHash = ArgumentCaptor.forClass(String.class);
        verify(sessions).insert(
                tokenHash.capture(),
                eq(1L),
                anyLong(),
                eq(result.expiresAt()),
                eq("JUnit"),
                eq("10.0.0.1")
        );
        assertThat(tokenHash.getValue()).isEqualTo(sha256(result.token()));
    }

    @Test
    void meRejectsMissingToken() {
        assertThatThrownBy(() -> authService.me(null))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("未登录");
                });

        assertThatThrownBy(() -> authService.me("   "))
                .isInstanceOf(ApiException.class);

        verifyNoInteractions(sessions, users);
    }

    @Test
    void meRejectsExpiredOrRevokedSession() {
        when(sessions.findActive(anyString(), anyLong())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.me(RAW_TOKEN))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("登录已过期，请重新登录");
                });

        verify(sessions).findActive(eq(sha256(RAW_TOKEN)), anyLong());
    }

    @Test
    void meReturnsUserAndRefreshesSessionLastSeen() {
        Session session = session(7, 1);
        when(sessions.findActive(eq(sha256(RAW_TOKEN)), anyLong())).thenReturn(Optional.of(session));
        when(users.findById(1L)).thenReturn(Optional.of(user(1)));

        UserResponse response = authService.me(RAW_TOKEN);

        assertThat(response).isEqualTo(new UserResponse(1L, "alice@example.com", "Alice", "USER"));
        verify(sessions).touch(eq(7L), anyLong());
    }

    @Test
    void meRejectsWhenUserNoLongerExists() {
        when(sessions.findActive(anyString(), anyLong())).thenReturn(Optional.of(session(7, 1)));
        when(users.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.me(RAW_TOKEN))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("用户不存在");
                });
    }

    @Test
    void meRejectsDisabledUser() {
        User disabled = new User(
                1L, "alice@example.com", "encoded:password123", "Alice",
                "USER", 0, null, 1_000L, 1_000L
        );
        when(sessions.findActive(anyString(), anyLong())).thenReturn(Optional.of(session(7, 1)));
        when(users.findById(1L)).thenReturn(Optional.of(disabled));

        assertThatThrownBy(() -> authService.me(RAW_TOKEN))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
                    assertThat(ex.getMessage()).isEqualTo("账号已被禁用");
                });
    }

    @Test
    void requireAdminRejectsNormalUser() {
        when(sessions.findActive(anyString(), anyLong())).thenReturn(Optional.of(session(7, 1)));
        when(users.findById(1L)).thenReturn(Optional.of(user(1)));

        assertThatThrownBy(() -> authService.requireAdmin(RAW_TOKEN))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
                    assertThat(ex.getMessage()).isEqualTo("需要管理员权限");
                });
    }

    @Test
    void requireAdminReturnsAdminPrincipal() {
        User admin = new User(
                9L, "admin@example.com", "encoded:password123", "管理员",
                "ADMIN", 1, null, 1_000L, 1_000L
        );
        when(sessions.findActive(anyString(), anyLong())).thenReturn(Optional.of(session(8, 9)));
        when(users.findById(9L)).thenReturn(Optional.of(admin));

        AdminPrincipal principal = authService.requireAdmin(RAW_TOKEN);

        assertThat(principal).isEqualTo(new AdminPrincipal(9L, "admin@example.com", "管理员", "ADMIN"));
    }

    @Test
    void logoutIgnoresBlankToken() {
        authService.logout(null);
        authService.logout("   ");

        verifyNoInteractions(sessions);
    }

    @Test
    void logoutRevokesSessionByTokenHash() {
        authService.logout(RAW_TOKEN);

        verify(sessions).revoke(eq(sha256(RAW_TOKEN)), anyLong());
    }

    private static User user(long id) {
        return new User(
                id, "alice@example.com", "encoded:password123", "Alice",
                "USER", 1, null, 1_000L, 1_000L
        );
    }

    private static Session session(long id, long userId) {
        return new Session(
                id, sha256(RAW_TOKEN), userId, 1_000L,
                System.currentTimeMillis() + 86_400_000L, 1_000L, null,
                "JUnit", "127.0.0.1"
        );
    }

    private static String sha256(String value) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
