package com.example.service.admin;

import com.example.service.auth.User;
import com.example.service.auth.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminBootstrapServiceTest {

    @Mock
    private UserRepository users;

    private AdminBootstrapService service;

    @BeforeEach
    void setUp() {
        PasswordEncoder encoder = new PasswordEncoder() {
            @Override
            public String encode(CharSequence rawPassword) {
                return "encoded:" + rawPassword;
            }

            @Override
            public boolean matches(CharSequence rawPassword, String encodedPassword) {
                return encodedPassword.equals("encoded:" + rawPassword);
            }
        };
        service = new AdminBootstrapService(users, encoder);
    }

    @Test
    void doesNothingWhenAnActiveAdminAlreadyExists() {
        when(users.countActiveAdmins()).thenReturn(1L);

        service.ensureDefaultAdmin("admin@example.com", "Admin123456", "管理员");

        verify(users, never()).existsByEmail(anyString());
        verify(users, never()).insert(anyString(), anyString(), anyString(), anyLong(), anyString());
    }

    @Test
    void promotesExistingUserToActiveAdmin() {
        User existing = new User(
                5L, "admin@example.com", "old-hash", "旧管理员",
                "USER", 0, null, 1_000L, 1_000L
        );
        when(users.countActiveAdmins()).thenReturn(0L);
        when(users.existsByEmail("admin@example.com")).thenReturn(true);
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.of(existing));

        service.ensureDefaultAdmin(" Admin@Example.COM ", "Admin123456", "管理员");

        verify(users).updateRole(eq(5L), eq("ADMIN"), anyLong());
        verify(users).updateStatus(eq(5L), eq(1), anyLong());
        verify(users, never()).insert(anyString(), anyString(), anyString(), anyLong(), anyString());
    }

    @Test
    void createsDefaultAdminWithNormalizedEmailAndEncodedPassword() {
        when(users.countActiveAdmins()).thenReturn(0L);
        when(users.existsByEmail("admin@example.com")).thenReturn(false);

        service.ensureDefaultAdmin(" Admin@Example.COM ", "Admin123456", "管理员");

        ArgumentCaptor<String> email = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> passwordHash = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> nickname = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<String> role = ArgumentCaptor.forClass(String.class);
        verify(users).insert(
                email.capture(),
                passwordHash.capture(),
                nickname.capture(),
                anyLong(),
                role.capture()
        );

        assertThat(email.getValue()).isEqualTo("admin@example.com");
        assertThat(passwordHash.getValue()).isEqualTo("encoded:Admin123456");
        assertThat(nickname.getValue()).isEqualTo("管理员");
        assertThat(role.getValue()).isEqualTo("ADMIN");
    }

    @Test
    void failsWhenEmailExistsButUserCannotBeLoaded() {
        when(users.countActiveAdmins()).thenReturn(0L);
        when(users.existsByEmail("admin@example.com")).thenReturn(true);
        when(users.findByEmail("admin@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() ->
                service.ensureDefaultAdmin("admin@example.com", "Admin123456", "管理员"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("管理员账号不存在");

        verify(users, never()).insert(anyString(), anyString(), anyString(), anyLong(), anyString());
    }

    @Test
    void doesNotTouchRepositoriesBeforeCheckingActiveAdmins() {
        when(users.countActiveAdmins()).thenReturn(0L);
        when(users.existsByEmail("admin@example.com")).thenReturn(false);

        service.ensureDefaultAdmin("admin@example.com", "Admin123456", "管理员");

        verify(users).countActiveAdmins();
        verify(users).existsByEmail("admin@example.com");
    }
}
