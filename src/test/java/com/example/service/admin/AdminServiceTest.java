package com.example.service.admin;

import com.example.service.admin.dto.AdminOverviewResponse;
import com.example.service.admin.dto.AdminSessionResponse;
import com.example.service.admin.dto.AdminSystemResponse;
import com.example.service.admin.dto.AdminUserResponse;
import com.example.service.common.ApiException;
import com.example.service.common.PageResponse;
import com.example.service.auth.Session;
import com.example.service.auth.User;
import com.example.service.auth.SessionRepository;
import com.example.service.auth.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AdminServiceTest {

    @Mock
    private UserRepository users;

    @Mock
    private SessionRepository sessions;

    private AdminService adminService;

    @BeforeEach
    void setUp() {
        adminService = new AdminService(users, sessions, "jdbc:sqlite:test.db");
    }

    @Test
    void overviewAggregatesUserAndSessionStatistics() {
        when(users.countAll()).thenReturn(10L);
        when(users.countActive()).thenReturn(7L);
        when(users.countByRole("ADMIN")).thenReturn(2L);
        when(sessions.countActive(anyLong())).thenReturn(3L);

        AdminOverviewResponse response = adminService.overview();

        assertThat(response.totalUsers()).isEqualTo(10);
        assertThat(response.activeUsers()).isEqualTo(7);
        assertThat(response.disabledUsers()).isEqualTo(3);
        assertThat(response.adminUsers()).isEqualTo(2);
        assertThat(response.activeSessions()).isEqualTo(3);
        assertThat(response.uptimeMs()).isNotNegative();
        assertThat(response.serverTime()).isNotBlank();
    }

    @Test
    void listUsersClampsPageAndSizeAndCalculatesOffset() {
        when(users.countByKeyword(" bob ")).thenReturn(0L);
        when(users.findPage(" bob ", 100, 200)).thenReturn(List.of());

        PageResponse<AdminUserResponse> response = adminService.listUsers(3, 500, " bob ");

        assertThat(response.page()).isEqualTo(3);
        assertThat(response.size()).isEqualTo(100);
        assertThat(response.total()).isZero();
        assertThat(response.items()).isEmpty();
        verify(users).findPage(" bob ", 100, 200);
    }

    @Test
    void listUsersUsesMinimumPageAndSize() {
        when(users.countByKeyword(null)).thenReturn(1L);
        User user = user(5L, "bob@example.com", "Bob", "USER", 1, 1_000L, 2_000L);
        when(users.findPage(null, 1, 0)).thenReturn(List.of(user));

        PageResponse<AdminUserResponse> response = adminService.listUsers(0, 0, null);

        assertThat(response.page()).isEqualTo(1);
        assertThat(response.size()).isEqualTo(1);
        assertThat(response.items()).containsExactly(
                new AdminUserResponse(5L, "bob@example.com", "Bob", "USER", 1,
                        false, null, 0, 1_000L, 2_000L)
        );
    }

    @Test
    void listSessionsJoinsUserInfoAndHandlesMissingUsers() {
        Session first = session(1L, 10L);
        Session second = session(2L, 11L);
        Session orphan = session(3L, 99L);
        when(sessions.countActive(anyLong())).thenReturn(3L);
        when(sessions.findActivePage(anyLong(), eq(20), eq(0))).thenReturn(List.of(first, second, orphan));
        when(users.findByIds(anyList())).thenReturn(List.of(
                user(10L, "a@example.com", "A", "USER", 1, 1L, 2L),
                user(11L, "b@example.com", "B", "ADMIN", 1, 1L, 2L)
        ));

        PageResponse<AdminSessionResponse> response = adminService.listSessions(1, 20);

        assertThat(response.total()).isEqualTo(3);
        assertThat(response.items()).hasSize(3);
        assertThat(response.items().get(0).email()).isEqualTo("a@example.com");
        assertThat(response.items().get(1).email()).isEqualTo("b@example.com");
        assertThat(response.items().get(2).email()).isNull();
        assertThat(response.items().get(2).nickname()).isNull();
    }

    @Test
    void updateUserStatusRejectsUnknownUser() {
        when(users.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminService.updateUserStatus(5L, 0, 9L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getMessage()).isEqualTo("用户不存在");
                });

        verifyNoInteractions(sessions);
    }

    @Test
    void updateUserStatusRejectsDisablingCurrentAdmin() {
        when(users.findById(9L)).thenReturn(Optional.of(user(9L, "admin@example.com", "管理员", "ADMIN", 1, 1L, 2L)));

        assertThatThrownBy(() -> adminService.updateUserStatus(9L, 0, 9L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).isEqualTo("不能禁用当前登录的管理员");
                });

        verify(users, never()).updateStatus(anyLong(), eq(0), anyLong());
    }

    @Test
    void updateUserStatusRejectsDisablingLastActiveAdmin() {
        when(users.findById(5L)).thenReturn(Optional.of(user(5L, "admin@example.com", "管理员", "ADMIN", 1, 1L, 2L)));
        when(users.countActiveAdmins()).thenReturn(1L);

        assertThatThrownBy(() -> adminService.updateUserStatus(5L, 0, 9L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).isEqualTo("至少保留一个可用管理员");
                });

        verify(users, never()).updateStatus(anyLong(), eq(0), anyLong());
    }

    @Test
    void updateUserStatusDisablesUserAndRevokesSessions() {
        when(users.findById(5L)).thenReturn(Optional.of(user(5L, "bob@example.com", "Bob", "USER", 1, 1L, 2L)));

        adminService.updateUserStatus(5L, 0, 9L);

        verify(users).updateStatus(eq(5L), eq(0), anyLong());
        verify(sessions).revokeAllForUser(eq(5L), anyLong());
    }

    @Test
    void updateUserStatusEnablesUserWithoutRevokingSessions() {
        when(users.findById(5L)).thenReturn(Optional.of(user(5L, "bob@example.com", "Bob", "USER", 0, 1L, 2L)));

        adminService.updateUserStatus(5L, 1, 9L);

        verify(users).updateStatus(eq(5L), eq(1), anyLong());
        verify(sessions, never()).revokeAllForUser(anyLong(), anyLong());
    }

    @Test
    void updateUserRoleRejectsUnknownUser() {
        when(users.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminService.updateUserRole(5L, "ADMIN", 9L))
                .isInstanceOfSatisfying(ApiException.class, ex ->
                        assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void updateUserRoleRejectsDemotingCurrentAdmin() {
        when(users.findById(9L)).thenReturn(Optional.of(user(9L, "admin@example.com", "管理员", "ADMIN", 1, 1L, 2L)));

        assertThatThrownBy(() -> adminService.updateUserRole(9L, "USER", 9L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).isEqualTo("不能取消当前登录管理员的权限");
                });

        verify(users, never()).updateRole(anyLong(), anyString(), anyLong());
    }

    @Test
    void updateUserRoleRejectsDemotingLastActiveAdmin() {
        when(users.findById(5L)).thenReturn(Optional.of(user(5L, "admin@example.com", "管理员", "ADMIN", 1, 1L, 2L)));
        when(users.countActiveAdmins()).thenReturn(1L);

        assertThatThrownBy(() -> adminService.updateUserRole(5L, "USER", 9L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(ex.getMessage()).isEqualTo("至少保留一个可用管理员");
                });

        verify(users, never()).updateRole(anyLong(), eq("USER"), anyLong());
    }

    @Test
    void updateUserRoleDemotesUserAndRevokesSessions() {
        when(users.findById(5L)).thenReturn(Optional.of(user(5L, "admin@example.com", "管理员", "ADMIN", 1, 1L, 2L)));
        when(users.countActiveAdmins()).thenReturn(2L);

        adminService.updateUserRole(5L, "USER", 9L);

        verify(users).updateRole(eq(5L), eq("USER"), anyLong());
        verify(sessions).revokeAllForUser(eq(5L), anyLong());
    }

    @Test
    void updateUserRolePromotesUserWithoutRevokingSessions() {
        when(users.findById(5L)).thenReturn(Optional.of(user(5L, "bob@example.com", "Bob", "USER", 1, 1L, 2L)));

        adminService.updateUserRole(5L, "ADMIN", 9L);

        verify(users).updateRole(eq(5L), eq("ADMIN"), anyLong());
        verify(sessions, never()).revokeAllForUser(anyLong(), anyLong());
    }

    @Test
    void listUsersMarksLockedUserAndKeepsFailureCount() {
        long lockedUntil = System.currentTimeMillis() + Duration.ofHours(1).toMillis();
        User locked = new User(
                5L, "bob@example.com", "hash", "Bob", "USER", 1,
                2_000L, 1_000L, 2_000L, 5, 1_500L, lockedUntil
        );
        when(users.countByKeyword(null)).thenReturn(1L);
        when(users.findPage(null, 10, 0)).thenReturn(List.of(locked));

        AdminUserResponse response = adminService.listUsers(1, 10, null).items().get(0);

        assertThat(response.locked()).isTrue();
        assertThat(response.lockedUntil()).isEqualTo(lockedUntil);
        assertThat(response.failedLoginCount()).isEqualTo(5);
    }

    @Test
    void unlockUserClearsLoginLock() {
        when(users.findById(5L))
                .thenReturn(Optional.of(user(5L, "bob@example.com", "Bob", "USER", 1, 1L, 2L)));

        adminService.unlockUser(5L, 9L);

        verify(users).clearLoginLock(eq(5L), anyLong());
    }

    @Test
    void unlockUserRejectsUnknownUser() {
        when(users.findById(5L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> adminService.unlockUser(5L, 9L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getMessage()).isEqualTo("用户不存在");
                });

        verify(users, never()).clearLoginLock(anyLong(), anyLong());
    }

    @Test
    void revokeSessionRejectsMissingOrAlreadyRevokedSession() {
        when(sessions.revokeById(eq(12L), anyLong())).thenReturn(0);

        assertThatThrownBy(() -> adminService.revokeSession(12L))
                .isInstanceOfSatisfying(ApiException.class, ex -> {
                    assertThat(ex.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(ex.getMessage()).isEqualTo("会话不存在或已失效");
                });
    }

    @Test
    void revokeSessionSucceedsWhenSessionWasActive() {
        when(sessions.revokeById(eq(12L), anyLong())).thenReturn(1);

        adminService.revokeSession(12L);

        verify(sessions).revokeById(eq(12L), anyLong());
    }

    @Test
    void systemReportsRuntimeAndDatabaseInformation() {
        when(users.countAll()).thenReturn(4L);
        when(sessions.countAll()).thenReturn(6L);
        when(sessions.countActive(anyLong())).thenReturn(2L);

        AdminSystemResponse response = adminService.system();

        assertThat(response.dbUrl()).isEqualTo("jdbc:sqlite:test.db");
        assertThat(response.totalUsers()).isEqualTo(4);
        assertThat(response.totalSessions()).isEqualTo(6);
        assertThat(response.activeSessions()).isEqualTo(2);
        assertThat(response.javaVersion()).isNotBlank();
        assertThat(response.osName()).isNotBlank();
        assertThat(response.availableProcessors()).isPositive();
        assertThat(response.usedMemoryBytes()).isNotNegative();
        assertThat(response.maxMemoryBytes()).isPositive();
        assertThat(response.serverTime()).isNotBlank();
    }

    private static User user(long id,
                             String email,
                             String nickname,
                             String role,
                             int status,
                             long createdAt,
                             Long lastLoginAt) {
        return new User(id, email, "hash", nickname, role, status, lastLoginAt, createdAt, createdAt);
    }

    private static Session session(long id, long userId) {
        return new Session(id, "hash-" + id, userId, 1_000L, 2_000L, 1_500L, null, "JUnit", "127.0.0.1");
    }
}
