package com.example.service.admin;

import com.example.service.admin.dto.AdminOverviewResponse;
import com.example.service.admin.AdminPrincipal;
import com.example.service.admin.dto.AdminSessionResponse;
import com.example.service.admin.dto.AdminSystemResponse;
import com.example.service.admin.AdminUseCase;
import com.example.service.admin.dto.AdminUserResponse;
import com.example.service.admin.dto.UpdateUserRoleRequest;
import com.example.service.admin.dto.UpdateUserStatusRequest;
import com.example.service.common.ApiResponse;
import com.example.service.common.PageResponse;
import com.example.service.web.AdminAuthInterceptor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AdminControllerTest {

    private AdminUseCase adminUseCase;
    private AdminController controller;
    private MockHttpServletRequest request;

    @BeforeEach
    void setUp() {
        adminUseCase = mock(AdminUseCase.class);
        controller = new AdminController(adminUseCase);
        request = new MockHttpServletRequest();
        request.setAttribute(
                AdminAuthInterceptor.ADMIN_ATTRIBUTE,
                new AdminPrincipal(9L, "admin@example.com", "管理员", "ADMIN")
        );
    }

    @Test
    void overviewDelegatesToUseCase() {
        AdminOverviewResponse overview = new AdminOverviewResponse(1, 1, 0, 1, 1, 10, "now");
        when(adminUseCase.overview()).thenReturn(overview);

        ApiResponse<AdminOverviewResponse> response = controller.overview();

        assertThat(response.data()).isSameAs(overview);
    }

    @Test
    void usersPassesPagingAndKeyword() {
        PageResponse<AdminUserResponse> page = new PageResponse<>(
                2, 10, 11,
                List.of(new AdminUserResponse(1, "a@example.com", "A", "USER", 1,
                        false, null, 0, 1, null))
        );
        when(adminUseCase.listUsers(2, 10, "a@example.com")).thenReturn(page);

        ApiResponse<PageResponse<AdminUserResponse>> response =
                controller.users(2, 10, "a@example.com");

        assertThat(response.data()).isSameAs(page);
    }

    @Test
    void updateUserStatusUsesCurrentAdminIdFromRequestAttribute() {
        controller.updateUserStatus(5L, new UpdateUserStatusRequest(0), request);

        verify(adminUseCase).updateUserStatus(5L, 0, 9L);
    }

    @Test
    void updateUserRoleUsesCurrentAdminIdFromRequestAttribute() {
        controller.updateUserRole(5L, new UpdateUserRoleRequest("ADMIN"), request);

        verify(adminUseCase).updateUserRole(5L, "ADMIN", 9L);
    }

    @Test
    void unlockUserUsesCurrentAdminIdFromRequestAttribute() {
        controller.unlockUser(5L, request);

        verify(adminUseCase).unlockUser(5L, 9L);
    }

    @Test
    void sessionsPassesPaging() {
        PageResponse<AdminSessionResponse> page = new PageResponse<>(1, 20, 0, List.of());
        when(adminUseCase.listSessions(1, 20)).thenReturn(page);

        ApiResponse<PageResponse<AdminSessionResponse>> response = controller.sessions(1, 20);

        assertThat(response.data()).isSameAs(page);
    }

    @Test
    void revokeSessionDelegatesToUseCase() {
        controller.revokeSession(12L);

        verify(adminUseCase).revokeSession(12L);
    }

    @Test
    void systemDelegatesToUseCase() {
        AdminSystemResponse system = new AdminSystemResponse(
                "24", "Windows", "amd64", 8, "jdbc:sqlite:test.db",
                1, 2, 1, 10, 100, 200, "now"
        );
        when(adminUseCase.system()).thenReturn(system);

        ApiResponse<AdminSystemResponse> response = controller.system();

        assertThat(response.data()).isSameAs(system);
    }
}
