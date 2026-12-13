package com.example.service.admin;

import com.example.service.admin.dto.AdminOverviewResponse;
import com.example.service.admin.dto.AdminSessionResponse;
import com.example.service.admin.dto.AdminSystemResponse;
import com.example.service.admin.dto.AdminUserResponse;
import com.example.service.common.PageResponse;

public interface AdminUseCase {

    AdminOverviewResponse overview();

    PageResponse<AdminUserResponse> listUsers(int page, int size, String keyword);

    void updateUserStatus(long id, int status, long currentAdminId);

    void updateUserRole(long id, String role, long currentAdminId);

    void unlockUser(long id, long currentAdminId);

    PageResponse<AdminSessionResponse> listSessions(int page, int size);

    void revokeSession(long sessionId);

    AdminSystemResponse system();
}
