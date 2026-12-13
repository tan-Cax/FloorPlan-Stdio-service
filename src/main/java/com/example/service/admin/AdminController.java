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
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin")
public class AdminController {

    private final AdminUseCase adminUseCase;

    public AdminController(AdminUseCase adminUseCase) {
        this.adminUseCase = adminUseCase;
    }

    @GetMapping("/overview")
    public ApiResponse<AdminOverviewResponse> overview() {
        return ApiResponse.ok(adminUseCase.overview());
    }

    @GetMapping("/users")
    public ApiResponse<PageResponse<AdminUserResponse>> users(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String keyword
    ) {
        return ApiResponse.ok(adminUseCase.listUsers(page, size, keyword));
    }

    @PatchMapping("/users/{id}/status")
    public ApiResponse<Void> updateUserStatus(
            @PathVariable long id,
            @Valid @RequestBody UpdateUserStatusRequest request,
            HttpServletRequest httpRequest
    ) {
        adminUseCase.updateUserStatus(id, request.status(), currentAdmin(httpRequest).id());
        return ApiResponse.ok("已更新用户状态", null);
    }

    @PatchMapping("/users/{id}/role")
    public ApiResponse<Void> updateUserRole(
            @PathVariable long id,
            @Valid @RequestBody UpdateUserRoleRequest request,
            HttpServletRequest httpRequest
    ) {
        adminUseCase.updateUserRole(id, request.role(), currentAdmin(httpRequest).id());
        return ApiResponse.ok("已更新用户角色", null);
    }

    @PostMapping("/users/{id}/unlock")
    public ApiResponse<Void> unlockUser(
            @PathVariable long id,
            HttpServletRequest httpRequest
    ) {
        adminUseCase.unlockUser(id, currentAdmin(httpRequest).id());
        return ApiResponse.ok("账号已解除登录锁定", null);
    }

    @GetMapping("/sessions")
    public ApiResponse<PageResponse<AdminSessionResponse>> sessions(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.ok(adminUseCase.listSessions(page, size));
    }

    @DeleteMapping("/sessions/{id}")
    public ApiResponse<Void> revokeSession(@PathVariable long id) {
        adminUseCase.revokeSession(id);
        return ApiResponse.ok("会话已撤销", null);
    }

    @GetMapping("/system")
    public ApiResponse<AdminSystemResponse> system() {
        return ApiResponse.ok(adminUseCase.system());
    }

    private AdminPrincipal currentAdmin(HttpServletRequest request) {
        return (AdminPrincipal) request.getAttribute(AdminAuthInterceptor.ADMIN_ATTRIBUTE);
    }
}
