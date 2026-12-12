package com.example.service.api.admin;

import com.example.service.common.PageResponse;

public interface AdminUseCase {

    AdminOverviewResponse overview();

    PageResponse<AdminUserResponse> listUsers(int page, int size, String keyword);

    void updateUserStatus(long id, int status, long currentAdminId);

    void updateUserRole(long id, String role, long currentAdminId);

    PageResponse<AdminSessionResponse> listSessions(int page, int size);

    void revokeSession(long sessionId);

    AdminSystemResponse system();
}
