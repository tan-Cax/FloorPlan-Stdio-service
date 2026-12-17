package com.example.service.project;

import com.example.service.auth.AuthUseCase;
import com.example.service.auth.dto.UserResponse;
import com.example.service.common.ApiResponse;
import com.example.service.project.dto.ProjectShareResponse;
import com.example.service.project.dto.ProjectShareStatus;
import com.example.service.project.dto.ShareCreateRequest;
import com.example.service.web.CookieService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/projects")
public class ProjectShareController {

    private final ProjectAccessService accessService;
    private final ProjectShareService shares;
    private final AuthUseCase auth;
    private final CookieService cookies;

    public ProjectShareController(
            ProjectAccessService accessService,
            ProjectShareService shares,
            AuthUseCase auth,
            CookieService cookies
    ) {
        this.accessService = accessService;
        this.shares = shares;
        this.auth = auth;
        this.cookies = cookies;
    }

    @PostMapping("/{id}/share")
    public ApiResponse<ProjectShareResponse> create(
            @PathVariable String id,
            @RequestBody(required = false) ShareCreateRequest body,
            HttpServletRequest request
    ) {
        ProjectShareResponse created = shares.create(
                accessService.resolveById(currentUserId(request), id),
                body == null ? null : body.expiresInHours()
        );
        return ApiResponse.ok("分享链接已生成", created);
    }

    @PostMapping("/by-client/{clientProjectId}/share")
    public ApiResponse<ProjectShareResponse> createByClient(
            @PathVariable String clientProjectId,
            @RequestBody(required = false) ShareCreateRequest body,
            HttpServletRequest request
    ) {
        ProjectShareResponse created = shares.create(
                accessService.resolveByClientId(currentUserId(request), clientProjectId),
                body == null ? null : body.expiresInHours()
        );
        return ApiResponse.ok("分享链接已生成", created);
    }

    @GetMapping("/{id}/share")
    public ApiResponse<ProjectShareStatus> status(
            @PathVariable String id,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(shares.status(accessService.resolveById(currentUserId(request), id)));
    }

    @GetMapping("/by-client/{clientProjectId}/share")
    public ApiResponse<ProjectShareStatus> statusByClient(
            @PathVariable String clientProjectId,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(shares.status(accessService.resolveByClientId(currentUserId(request), clientProjectId)));
    }

    @DeleteMapping("/{id}/share")
    public ApiResponse<Map<String, Object>> revoke(
            @PathVariable String id,
            HttpServletRequest request
    ) {
        int count = shares.revoke(accessService.resolveById(currentUserId(request), id));
        return ApiResponse.ok("分享链接已撤销", Map.of("revoked", count));
    }

    @DeleteMapping("/by-client/{clientProjectId}/share")
    public ApiResponse<Map<String, Object>> revokeByClient(
            @PathVariable String clientProjectId,
            HttpServletRequest request
    ) {
        int count = shares.revoke(accessService.resolveByClientId(currentUserId(request), clientProjectId));
        return ApiResponse.ok("分享链接已撤销", Map.of("revoked", count));
    }

    private long currentUserId(HttpServletRequest request) {
        UserResponse user = auth.me(cookies.readToken(request));
        return user.id();
    }
}
