package com.example.service.auth;

import com.example.service.auth.User;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Repository
public class UserRepository {

    private static final RowMapper<User> USER_ROW_MAPPER = (rs, rowNum) -> {
        long lastLogin = rs.getLong("last_login_at");
        Long lastLoginAt = rs.wasNull() ? null : lastLogin;
        int failedLoginCount = rs.getInt("failed_login_count");
        long windowStart = rs.getLong("failed_login_window_start");
        Long failedLoginWindowStart = rs.wasNull() ? null : windowStart;
        long lockedUntil = rs.getLong("locked_until");
        Long lockedUntilValue = rs.wasNull() ? null : lockedUntil;

        return new User(
                rs.getLong("id"),
                rs.getString("email"),
                rs.getString("password_hash"),
                rs.getString("nickname"),
                rs.getString("role"),
                rs.getInt("status"),
                lastLoginAt,
                rs.getLong("created_at"),
                rs.getLong("updated_at"),
                failedLoginCount,
                failedLoginWindowStart,
                lockedUntilValue
        );
    };

    private static final String SELECT_COLUMNS =
            "SELECT id, email, password_hash, nickname, role, status, " +
                    "last_login_at, created_at, updated_at, " +
                    "failed_login_count, failed_login_window_start, locked_until FROM users ";

    private final JdbcTemplate jdbc;

    public UserRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<User> findByEmail(String email) {
        return jdbc.query(
                SELECT_COLUMNS + "WHERE email = ?",
                USER_ROW_MAPPER,
                email
        ).stream().findFirst();
    }

    public Optional<User> findById(long id) {
        return jdbc.query(
                SELECT_COLUMNS + "WHERE id = ?",
                USER_ROW_MAPPER,
                id
        ).stream().findFirst();
    }

    public boolean existsByEmail(String email) {
        Integer count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email = ?",
                Integer.class,
                email
        );
        return count != null && count > 0;
    }

    public long insert(String email, String passwordHash, String nickname, long now, String role) {
        int rows = jdbc.update(
                "INSERT INTO users " +
                        "(email, password_hash, nickname, role, status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, 1, ?, ?)",
                email,
                passwordHash,
                nickname,
                role,
                now,
                now
        );
        if (rows != 1) {
            throw new IllegalStateException("创建用户失败");
        }
        Long id = jdbc.queryForObject(
                "SELECT id FROM users WHERE email = ?",
                Long.class,
                email
        );
        return Objects.requireNonNull(id, "创建用户后未找到用户 ID");
    }

    public long countByRole(String role) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE role = ?",
                Long.class,
                role
        );
        return count == null ? 0 : count;
    }

    public long countActiveAdmins() {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE role = 'ADMIN' AND status = 1",
                Long.class
        );
        return count == null ? 0 : count;
    }

    public void updateRole(long id, String role, long now) {
        jdbc.update(
                "UPDATE users SET role = ?, updated_at = ? WHERE id = ?",
                role,
                now,
                id
        );
    }

    public void updateStatus(long id, int status, long now) {
        jdbc.update(
                "UPDATE users SET status = ?, updated_at = ? WHERE id = ?",
                status,
                now,
                id
        );
    }

    public void touchLastLogin(long id, long now) {
        jdbc.update(
                "UPDATE users SET last_login_at = ?, updated_at = ? WHERE id = ?",
                now,
                now,
                id
        );
    }

    /**
     * 记录一次密码错误：在一条 SQL 中完成窗口重置、次数累加和锁定判断。
     * SQLite 的 SET 表达式都基于更新前的行值。
     */
    public Optional<LoginFailureState> recordLoginFailure(
            long id,
            long now,
            long windowMillis,
            int maxFailures,
            long lockMillis
    ) {
        int updated = jdbc.update(
                """
                UPDATE users
                SET failed_login_count = CASE
                        WHEN failed_login_window_start IS NULL
                             OR ? - failed_login_window_start > ? THEN 1
                        ELSE failed_login_count + 1
                    END,
                    failed_login_window_start = CASE
                        WHEN failed_login_window_start IS NULL
                             OR ? - failed_login_window_start > ? THEN ?
                        ELSE failed_login_window_start
                    END,
                    locked_until = CASE
                        WHEN failed_login_window_start IS NULL
                             OR ? - failed_login_window_start > ? THEN NULL
                        WHEN failed_login_count + 1 >= ? THEN ?
                        ELSE locked_until
                    END,
                    updated_at = ?
                WHERE id = ?
                """,
                now,
                windowMillis,
                now,
                windowMillis,
                now,
                now,
                windowMillis,
                maxFailures,
                now + lockMillis,
                now,
                id
        );

        if (updated == 0) {
            return Optional.empty();
        }

        return jdbc.query(
                "SELECT failed_login_count, failed_login_window_start, locked_until " +
                        "FROM users WHERE id = ?",
                (rs, rowNum) -> {
                    int count = rs.getInt("failed_login_count");
                    long windowStart = rs.getLong("failed_login_window_start");
                    Long windowStartValue = rs.wasNull() ? null : windowStart;
                    long locked = rs.getLong("locked_until");
                    Long lockedUntil = rs.wasNull() ? null : locked;
                    return new LoginFailureState(count, windowStartValue, lockedUntil);
                },
                id
        ).stream().findFirst();
    }

    /** 登录成功：更新最近登录时间，并清空失败计数、统计窗口和锁定状态。 */
    public void recordLoginSuccess(long id, long now) {
        jdbc.update(
                "UPDATE users SET last_login_at = ?, updated_at = ?, " +
                        "failed_login_count = 0, failed_login_window_start = NULL, " +
                        "locked_until = NULL WHERE id = ?",
                now,
                now,
                id
        );
    }

    /** 管理员解封：只清除登录锁定和失败计数，不改变启用/禁用状态。 */
    public void clearLoginLock(long id, long now) {
        jdbc.update(
                "UPDATE users SET updated_at = ?, failed_login_count = 0, " +
                        "failed_login_window_start = NULL, locked_until = NULL WHERE id = ?",
                now,
                id
        );
    }

    public record LoginFailureState(
            int failedCount,
            Long windowStart,
            Long lockedUntil
    ) {
        public boolean isLockedAt(long now) {
            return lockedUntil != null && lockedUntil > now;
        }
    }

    public long countAll() {
        return count("SELECT COUNT(*) FROM users");
    }

    public long countActive() {
        return countByStatus(1);
    }

    public long countDisabled() {
        return countByStatus(0);
    }

    public long countByStatus(int status) {
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE status = ?",
                Long.class,
                status
        );
        return count == null ? 0 : count;
    }

    public long countByKeyword(String keyword) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return countAll();
        }
        String like = "%" + kw + "%";
        Long count = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE email LIKE ? OR nickname LIKE ?",
                Long.class,
                like,
                like
        );
        return count == null ? 0 : count;
    }

    public List<User> findPage(String keyword, int limit, int offset) {
        String kw = keyword == null ? "" : keyword.trim();
        if (kw.isEmpty()) {
            return jdbc.query(
                    SELECT_COLUMNS + "ORDER BY id DESC LIMIT ? OFFSET ?",
                    USER_ROW_MAPPER,
                    limit,
                    offset
            );
        }
        String like = "%" + kw + "%";
        return jdbc.query(
                SELECT_COLUMNS + "WHERE email LIKE ? OR nickname LIKE ? ORDER BY id DESC LIMIT ? OFFSET ?",
                USER_ROW_MAPPER,
                like,
                like,
                limit,
                offset
        );
    }

    public List<User> findByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(", ", Collections.nCopies(ids.size(), "?"));
        return jdbc.query(
                SELECT_COLUMNS + "WHERE id IN (" + placeholders + ")",
                USER_ROW_MAPPER,
                ids.toArray()
        );
    }

    private long count(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0 : value;
    }
}
