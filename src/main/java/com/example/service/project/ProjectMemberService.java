package com.example.service.project;

import com.example.service.auth.User;
import com.example.service.auth.UserRepository;
import com.example.service.common.ApiException;
import com.example.service.project.dto.AddProjectMemberRequest;
import com.example.service.project.dto.ProjectMemberResponse;
import com.example.service.project.dto.UpdateProjectMemberRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

@Service
public class ProjectMemberService {

    private static final Logger log = LoggerFactory.getLogger(ProjectMemberService.class);

    private final ProjectRepository projects;
    private final UserRepository users;

    public ProjectMemberService(ProjectRepository projects, UserRepository users) {
        this.projects = projects;
        this.users = users;
    }

    public List<ProjectMemberResponse> list(ProjectAccessService.Access access) {
        String projectId = access.project().id();
        List<ProjectMember> members = projects.listMembers(projectId);
        Set<Long> ids = new LinkedHashSet<>();
        for (ProjectMember member : members) {
            ids.add(member.userId());
        }
        Map<Long, User> userMap = new LinkedHashMap<>();
        if (!ids.isEmpty()) {
            for (User user : users.findByIds(ids)) {
                userMap.put(user.id(), user);
            }
        }
        return members.stream().map(member -> toResponse(member, userMap.get(member.userId()))).toList();
    }

    @Transactional
    public ProjectMemberResponse add(ProjectAccessService.Access access, AddProjectMemberRequest request) {
        requireOwner(access);
        String email = request.email() == null ? "" : request.email().trim().toLowerCase(Locale.ROOT);
        String role = ProjectAccessService.normalizeRole(request.role());
        User user = users.findByEmail(email)
                .orElseThrow(() -> ApiException.notFound("未找到该邮箱对应的用户，请先注册"));
        String projectId = access.project().id();
        if (projects.findMember(projectId, user.id()).isPresent()) {
            throw ApiException.conflict("该用户已是项目成员");
        }
        long now = System.currentTimeMillis();
        projects.insertMember(projectId, user.id(), role, now);
        log.info("[ProjectMember] add projectId={} actor={} userId={} role={}",
                projectId, access.project().ownerUserId(), user.id(), role);
        return new ProjectMemberResponse(user.id(), user.email(), user.nickname(), role, now);
    }

    @Transactional
    public ProjectMemberResponse updateRole(
            ProjectAccessService.Access access,
            long targetUserId,
            UpdateProjectMemberRequest request
    ) {
        requireOwner(access);
        String projectId = access.project().id();
        String role = ProjectAccessService.normalizeRole(request.role());
        ProjectMember target = projects.findMember(projectId, targetUserId)
                .orElseThrow(() -> ApiException.notFound("该用户不是项目成员"));
        if ("OWNER".equals(target.role()) && !"OWNER".equals(role)
                && projects.countMembersByRole(projectId, "OWNER") <= 1) {
            throw ApiException.badRequest("项目至少保留一名所有者，不能降级最后一名 OWNER");
        }
        long now = System.currentTimeMillis();
        projects.updateMemberRole(projectId, targetUserId, role, now);
        User user = users.findById(targetUserId).orElse(null);
        log.info("[ProjectMember] update-role projectId={} targetUserId={} role={}",
                projectId, targetUserId, role);
        return new ProjectMemberResponse(
                targetUserId,
                user == null ? "" : user.email(),
                user == null ? "" : user.nickname(),
                role,
                target.createdAt()
        );
    }

    @Transactional
    public void remove(ProjectAccessService.Access access, long targetUserId) {
        requireOwner(access);
        String projectId = access.project().id();
        ProjectMember target = projects.findMember(projectId, targetUserId)
                .orElseThrow(() -> ApiException.notFound("该用户不是项目成员"));
        if ("OWNER".equals(target.role())) {
            throw ApiException.badRequest("不能移除项目所有者");
        }
        projects.deleteMember(projectId, targetUserId);
        log.info("[ProjectMember] remove projectId={} targetUserId={}", projectId, targetUserId);
    }

    private static void requireOwner(ProjectAccessService.Access access) {
        if (!access.isOwner()) {
            throw ApiException.forbidden("需要项目所有者权限");
        }
    }

    private static ProjectMemberResponse toResponse(ProjectMember member, Optional<User> userOpt) {
        User user = userOpt.orElse(null);
        return new ProjectMemberResponse(
                member.userId(),
                user == null ? "" : user.email(),
                user == null ? "" : user.nickname(),
                member.role(),
                member.createdAt()
        );
    }

    private static ProjectMemberResponse toResponse(ProjectMember member, User user) {
        return toResponse(member, Optional.ofNullable(user));
    }
}
