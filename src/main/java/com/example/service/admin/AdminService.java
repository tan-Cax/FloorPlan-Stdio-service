package com.example.service.admin;

import com.example.service.admin.dto.AdminOverviewResponse;
import com.example.service.admin.dto.AdminSessionResponse;
import com.example.service.admin.dto.AdminSystemResponse;
import com.example.service.admin.AdminUseCase;
import com.example.service.admin.dto.AdminUserResponse;
import com.example.service.common.ApiException;
import com.example.service.common.PageResponse;
import com.example.service.auth.Session;
import com.example.service.auth.User;
import com.example.service.auth.SessionRepository;
import com.example.service.auth.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AdminService implements AdminUseCase {

    private static final Logger log = LoggerFactory.getLogger(AdminService.class);

    private final UserRepository users;
    private final SessionRepository sessions;
    private final String dbUrl;

    public AdminService(
            UserRepository users,
            SessionRepository sessions,
            @Value("${spring.datasource.url}") String dbUrl
    ) {
        this.users = users;
        this.sessions = sessions;
        this.dbUrl = dbUrl;
    }

    @Override
    public AdminOverviewResponse overview() {
        long now = System.currentTimeMillis();
        long totalUsers = users.countAll();
        long activeUsers = users.countActive();

        return new AdminOverviewResponse(
                totalUsers,
                activeUsers,
                totalUsers - activeUsers,
                users.countByRole("ADMIN"),
                sessions.countActive(now),
                ManagementFactory.getRuntimeMXBean().getUptime(),
                Instant.now().toString()
        );
    }

    @Override
    public PageResponse<AdminUserResponse> listUsers(int page, int size, String keyword) {
        int currentPage = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);

        long total = users.countByKeyword(keyword);
        long now = System.currentTimeMillis();
        List<AdminUserResponse> items = users
                .findPage(keyword, pageSize, (currentPage - 1) * pageSize)
                .stream()
                .map(user -> toUserResponse(user, now))
                .toList();

        return new PageResponse<>(currentPage, pageSize, total, items);
    }

    @Override
    @Transactional
    public void updateUserStatus(long id, int status, long currentAdminId) {
        User user = users.findById(id)
                .orElseThrow(() -> ApiException.notFound("用户不存在"));

        if (id == currentAdminId && status == 0) {
            throw ApiException.badRequest("不能禁用当前登录的管理员");
        }
        if ("ADMIN".equals(user.role()) && status == 0 && users.countActiveAdmins() <= 1) {
            throw ApiException.badRequest("至少保留一个可用管理员");
        }

        long now = System.currentTimeMillis();
        users.updateStatus(id, status, now);
        if (status == 0) {
            sessions.revokeAllForUser(id, now);
        }
        log.info("[Admin] update-user-status adminId={} userId={} status={}",
                currentAdminId, id, status);
    }

    @Override
    @Transactional
    public void updateUserRole(long id, String role, long currentAdminId) {
        User user = users.findById(id)
                .orElseThrow(() -> ApiException.notFound("用户不存在"));

        if (id == currentAdminId && !"ADMIN".equals(role)) {
            throw ApiException.badRequest("不能取消当前登录管理员的权限");
        }
        if ("ADMIN".equals(user.role())
                && !"ADMIN".equals(role)
                && users.countActiveAdmins() <= 1) {
            throw ApiException.badRequest("至少保留一个可用管理员");
        }

        long now = System.currentTimeMillis();
        users.updateRole(id, role, now);
        if (!"ADMIN".equals(role)) {
            sessions.revokeAllForUser(id, now);
        }
        log.info("[Admin] update-user-role adminId={} userId={} role={}",
                currentAdminId, id, role);
    }

    @Override
    @Transactional
    public void unlockUser(long id, long currentAdminId) {
        users.findById(id)
                .orElseThrow(() -> ApiException.notFound("用户不存在"));
        long now = System.currentTimeMillis();
        users.clearLoginLock(id, now);
        log.info("[Admin] unlock-user adminId={} userId={}", currentAdminId, id);
    }

    @Override
    public PageResponse<AdminSessionResponse> listSessions(int page, int size) {
        int currentPage = Math.max(page, 1);
        int pageSize = Math.min(Math.max(size, 1), 100);
        long now = System.currentTimeMillis();

        long total = sessions.countActive(now);
        List<Session> activeSessions = sessions.findActivePage(
                now,
                pageSize,
                (currentPage - 1) * pageSize
        );

        Map<Long, User> userById = users
                .findByIds(activeSessions.stream().map(Session::userId).distinct().toList())
                .stream()
                .collect(Collectors.toMap(User::id, Function.identity()));

        List<AdminSessionResponse> items = activeSessions.stream()
                .map(session -> toSessionResponse(session, userById.get(session.userId())))
                .toList();

        return new PageResponse<>(currentPage, pageSize, total, items);
    }

    @Override
    @Transactional
    public void revokeSession(long sessionId) {
        int updated = sessions.revokeById(sessionId, System.currentTimeMillis());
        if (updated == 0) {
            throw ApiException.notFound("会话不存在或已失效");
        }
        log.info("[Admin] revoke-session sessionId={}", sessionId);
    }

    @Override
    public AdminSystemResponse system() {
        Runtime runtime = Runtime.getRuntime();
        long now = System.currentTimeMillis();

        return new AdminSystemResponse(
                System.getProperty("java.version"),
                System.getProperty("os.name"),
                System.getProperty("os.arch"),
                runtime.availableProcessors(),
                dbUrl,
                users.countAll(),
                sessions.countAll(),
                sessions.countActive(now),
                ManagementFactory.getRuntimeMXBean().getUptime(),
                runtime.totalMemory() - runtime.freeMemory(),
                runtime.maxMemory(),
                Instant.now().toString()
        );
    }

    private AdminUserResponse toUserResponse(User user, long now) {
        boolean locked = user.lockedUntil() != null && user.lockedUntil() > now;
        return new AdminUserResponse(
                user.id(),
                user.email(),
                user.nickname(),
                user.role(),
                user.status(),
                locked,
                user.lockedUntil(),
                user.failedLoginCount(),
                user.createdAt(),
                user.lastLoginAt()
        );
    }

    private AdminSessionResponse toSessionResponse(Session session, User user) {
        return new AdminSessionResponse(
                session.id(),
                session.userId(),
                user == null ? null : user.email(),
                user == null ? null : user.nickname(),
                session.createdAt(),
                session.expiresAt(),
                session.lastSeenAt(),
                session.ip(),
                session.userAgent()
        );
    }
}
