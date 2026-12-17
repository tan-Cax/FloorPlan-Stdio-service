package com.example.service.project;

import com.example.service.auth.AuthUseCase;
import com.example.service.auth.dto.UserResponse;
import com.example.service.common.ApiResponse;
import com.example.service.project.dto.AddProjectMemberRequest;
import com.example.service.project.dto.ProjectMemberResponse;
import com.example.service.project.dto.UpdateProjectMemberRequest;
import com.example.service.web.CookieService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectMemberController {

    private final ProjectAccessService accessService;
    private final ProjectMemberService members;
    private final AuthUseCase auth;
    private final CookieService cookies;

    public ProjectMemberController(
            ProjectAccessService accessService,
            ProjectMemberService members,
            AuthUseCase auth,
            CookieService cookies
    ) {
        this.accessService = accessService;
        this.members = members;
        this.auth = auth;
        this.cookies = cookies;
    }

    @GetMapping("/{id}/members")
    public ApiResponse<List<ProjectMemberResponse>> list(
            @PathVariable String id,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(members.list(accessService.resolveById(currentUserId(request), id)));
    }

    @GetMapping("/by-client/{clientProjectId}/members")
    public ApiResponse<List<ProjectMemberResponse>> listByClient(
            @PathVariable String clientProjectId,
            HttpServletRequest request
    ) {
        return ApiResponse.ok(members.list(accessService.resolveByClientId(currentUserId(request), clientProjectId)));
    }

    @PostMapping("/{id}/members")
    public ApiResponse<ProjectMemberResponse> add(
            @PathVariable String id,
            @Valid @RequestBody AddProjectMemberRequest body,
            HttpServletRequest request
    ) {
        return ApiResponse.ok("已添加项目成员",
                members.add(accessService.resolveById(currentUserId(request), id), body));
    }

    @PostMapping("/by-client/{clientProjectId}/members")
    public ApiResponse<ProjectMemberResponse> addByClient(
            @PathVariable String clientProjectId,
            @Valid @RequestBody AddProjectMemberRequest body,
            HttpServletRequest request
    ) {
        return ApiResponse.ok("已添加项目成员",
                members.add(accessService.resolveByClientId(currentUserId(request), clientProjectId), body));
    }

    @PatchMapping("/{id}/members/{userId}")
    public ApiResponse<ProjectMemberResponse> updateRole(
            @PathVariable String id,
            @PathVariable long userId,
            @Valid @RequestBody UpdateProjectMemberRequest body,
            HttpServletRequest request
    ) {
        return ApiResponse.ok("成员角色已更新",
                members.updateRole(accessService.resolveById(currentUserId(request), id), userId, body));
    }

    @PatchMapping("/by-client/{clientProjectId}/members/{userId}")
    public ApiResponse<ProjectMemberResponse> updateRoleByClient(
            @PathVariable String clientProjectId,
            @PathVariable long userId,
            @Valid @RequestBody UpdateProjectMemberRequest body,
            HttpServletRequest request
    ) {
        return ApiResponse.ok("成员角色已更新",
                members.updateRole(accessService.resolveByClientId(currentUserId(request), clientProjectId), userId, body));
    }

    @DeleteMapping("/{id}/members/{userId}")
    public ApiResponse<Void> remove(
            @PathVariable String id,
            @PathVariable long userId,
            HttpServletRequest request
    ) {
        members.remove(accessService.resolveById(currentUserId(request), id), userId);
        return ApiResponse.ok("成员已移除", null);
    }

    @DeleteMapping("/by-client/{clientProjectId}/members/{userId}")
    public ApiResponse<Void> removeByClient(
            @PathVariable String clientProjectId,
            @PathVariable long userId,
            HttpServletRequest request
    ) {
        members.remove(accessService.resolveByClientId(currentUserId(request), clientProjectId), userId);
        return ApiResponse.ok("成员已移除", null);
    }

    private long currentUserId(HttpServletRequest request) {
        UserResponse user = auth.me(cookies.readToken(request));
        return user.id();
    }
}
