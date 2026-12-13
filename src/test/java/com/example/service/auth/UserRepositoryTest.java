package com.example.service.auth;

import com.example.service.auth.User;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class UserRepositoryTest {

    @TempDir
    Path tempDir;

    private SingleConnectionDataSource dataSource;
    private UserRepository repository;

    @BeforeEach
    void setUp() {
        Path database = tempDir.resolve("users-" + UUID.randomUUID() + ".db");
        dataSource = new SingleConnectionDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath(),
                true
        );
        dataSource.setDriverClassName("org.sqlite.JDBC");
        JdbcTemplate jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE users (
                    id            INTEGER PRIMARY KEY AUTOINCREMENT,
                    email         TEXT    NOT NULL UNIQUE COLLATE NOCASE,
                    password_hash TEXT    NOT NULL,
                    nickname      TEXT    NOT NULL,
                    role          TEXT    NOT NULL DEFAULT 'USER',
                    status        INTEGER NOT NULL DEFAULT 1,
                    last_login_at INTEGER,
                    failed_login_count       INTEGER NOT NULL DEFAULT 0,
                    failed_login_window_start INTEGER,
                    locked_until             INTEGER,
                    created_at    INTEGER NOT NULL,
                    updated_at    INTEGER NOT NULL
                )
                """);
        jdbc.execute("""
                CREATE TABLE sessions (
                    id           INTEGER PRIMARY KEY AUTOINCREMENT,
                    token_hash   TEXT    NOT NULL UNIQUE,
                    user_id      INTEGER NOT NULL,
                    created_at   INTEGER NOT NULL,
                    expires_at   INTEGER NOT NULL,
                    last_seen_at INTEGER,
                    revoked_at   INTEGER,
                    user_agent   TEXT,
                    ip           TEXT
                )
                """);
        repository = new UserRepository(jdbc);
    }

    @AfterEach
    void tearDown() {
        dataSource.close();
    }

    @Test
    void insertPersistsUserAndReturnsGeneratedId() {
        long id = repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");

        User user = repository.findById(id).orElseThrow();

        assertThat(id).isPositive();
        assertThat(user.email()).isEqualTo("alice@example.com");
        assertThat(user.passwordHash()).isEqualTo("hash");
        assertThat(user.nickname()).isEqualTo("Alice");
        assertThat(user.role()).isEqualTo("USER");
        assertThat(user.status()).isEqualTo(1);
        assertThat(user.lastLoginAt()).isNull();
        assertThat(user.createdAt()).isEqualTo(1_000L);
        assertThat(user.updatedAt()).isEqualTo(1_000L);
    }

    @Test
    void emailLookupsAreCaseInsensitive() {
        repository.insert("Alice@Example.COM", "hash", "Alice", 1_000L, "USER");

        assertThat(repository.existsByEmail("alice@example.com")).isTrue();
        assertThat(repository.findByEmail("ALICE@EXAMPLE.COM")).isPresent();
    }

    @Test
    void findByMissingEmailReturnsEmpty() {
        assertThat(repository.findByEmail("nobody@example.com")).isEmpty();
        assertThat(repository.findById(999L)).isEmpty();
    }

    @Test
    void countsUsersByStatusAndRole() {
        long first = repository.insert("a@example.com", "hash", "A", 1_000L, "USER");
        long second = repository.insert("b@example.com", "hash", "B", 1_000L, "ADMIN");
        repository.insert("c@example.com", "hash", "C", 1_000L, "ADMIN");
        repository.updateStatus(first, 0, 2_000L);

        assertThat(repository.countAll()).isEqualTo(3);
        assertThat(repository.countActive()).isEqualTo(2);
        assertThat(repository.countDisabled()).isEqualTo(1);
        assertThat(repository.countByStatus(0)).isEqualTo(1);
        assertThat(repository.countByRole("ADMIN")).isEqualTo(2);
        assertThat(repository.countActiveAdmins()).isEqualTo(2);

        repository.updateStatus(second, 0, 3_000L);

        assertThat(repository.countActiveAdmins()).isEqualTo(1);
    }

    @Test
    void updatesRoleStatusAndLastLoginTimestamp() {
        long id = repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");

        repository.updateRole(id, "ADMIN", 2_000L);
        repository.updateStatus(id, 0, 3_000L);
        repository.touchLastLogin(id, 4_000L);

        User user = repository.findById(id).orElseThrow();
        assertThat(user.role()).isEqualTo("ADMIN");
        assertThat(user.status()).isZero();
        assertThat(user.lastLoginAt()).isEqualTo(4_000L);
        assertThat(user.updatedAt()).isEqualTo(4_000L);
    }

    @Test
    void findPageOrdersByIdDescendingAndAppliesLimitOffset() {
        repository.insert("a@example.com", "hash", "A", 1_000L, "USER");
        repository.insert("b@example.com", "hash", "B", 1_000L, "USER");
        repository.insert("c@example.com", "hash", "C", 1_000L, "USER");

        List<User> firstPage = repository.findPage(null, 2, 0);
        List<User> secondPage = repository.findPage("", 2, 2);

        assertThat(firstPage).extracting(User::email)
                .containsExactly("c@example.com", "b@example.com");
        assertThat(secondPage).extracting(User::email)
                .containsExactly("a@example.com");
    }

    @Test
    void findPageFiltersByEmailOrNicknameAndCountsKeywordMatches() {
        repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");
        repository.insert("bob@example.com", "hash", "测试用户", 1_000L, "USER");

        assertThat(repository.countByKeyword(" ALI ")).isEqualTo(1);
        assertThat(repository.findPage("ali", 10, 0))
                .extracting(User::email)
                .containsExactly("alice@example.com");
        assertThat(repository.findPage("测试", 10, 0))
                .extracting(User::email)
                .containsExactly("bob@example.com");
        assertThat(repository.countByKeyword("   ")).isEqualTo(2);
    }

    @Test
    void findByIdsReturnsMatchingUsersAndHandlesEmptyInput() {
        long first = repository.insert("a@example.com", "hash", "A", 1_000L, "USER");
        long second = repository.insert("b@example.com", "hash", "B", 1_000L, "USER");
        repository.insert("c@example.com", "hash", "C", 1_000L, "USER");

        assertThat(repository.findByIds(List.of(first, second)))
                .extracting(User::email)
                .containsExactlyInAnyOrder("a@example.com", "b@example.com");
        assertThat(repository.findByIds(List.of())).isEmpty();
        assertThat(repository.findByIds(null)).isEmpty();
    }

    @Test
    void duplicateEmailIsRejectedByDatabase() {
        repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");

        assertThatThrownBy(() ->
                repository.insert("ALICE@example.com", "hash2", "Alice 2", 2_000L, "USER"))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    void recordLoginFailureCountsWithinWindowAndLocksAtFifthFailure() {
        long id = repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");
        long window = Duration.ofMinutes(20).toMillis();
        long lock = Duration.ofHours(12).toMillis();
        long start = 10_000_000L;

        for (int i = 1; i <= 4; i++) {
            UserRepository.LoginFailureState state = repository.recordLoginFailure(
                    id, start + i * 1_000L, window, 5, lock
            ).orElseThrow();
            assertThat(state.failedCount()).isEqualTo(i);
            assertThat(state.lockedUntil()).isNull();
        }

        long fifthTime = start + 5_000L;
        UserRepository.LoginFailureState locked = repository.recordLoginFailure(
                id, fifthTime, window, 5, lock
        ).orElseThrow();

        assertThat(locked.failedCount()).isEqualTo(5);
        assertThat(locked.windowStart()).isEqualTo(start + 1_000L);
        assertThat(locked.lockedUntil()).isEqualTo(fifthTime + lock);
        assertThat(locked.isLockedAt(fifthTime)).isTrue();

        User user = repository.findById(id).orElseThrow();
        assertThat(user.failedLoginCount()).isEqualTo(5);
        assertThat(user.lockedUntil()).isEqualTo(fifthTime + lock);
    }

    @Test
    void recordLoginFailureResetsWindowAfterTwentyMinutes() {
        long id = repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");
        long window = Duration.ofMinutes(20).toMillis();
        long start = 10_000_000L;

        repository.recordLoginFailure(id, start, window, 5, Duration.ofHours(12).toMillis());
        UserRepository.LoginFailureState state = repository.recordLoginFailure(
                id, start + window + 1, window, 5, Duration.ofHours(12).toMillis()
        ).orElseThrow();

        assertThat(state.failedCount()).isEqualTo(1);
        assertThat(state.windowStart()).isEqualTo(start + window + 1);
        assertThat(state.lockedUntil()).isNull();
    }

    @Test
    void recordLoginSuccessClearsFailuresAndUpdatesLastLogin() {
        long id = repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");
        long window = Duration.ofMinutes(20).toMillis();
        long lock = Duration.ofHours(12).toMillis();
        long start = 10_000_000L;
        for (int i = 0; i < 4; i++) {
            repository.recordLoginFailure(id, start + i * 1_000L, window, 5, lock);
        }

        repository.recordLoginSuccess(id, start + 4_000L);

        User user = repository.findById(id).orElseThrow();
        assertThat(user.failedLoginCount()).isZero();
        assertThat(user.failedLoginWindowStart()).isNull();
        assertThat(user.lockedUntil()).isNull();
        assertThat(user.lastLoginAt()).isEqualTo(start + 4_000L);
    }

    @Test
    void clearLoginLockUnlocksWithoutChangingStatus() {
        long id = repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");
        long window = Duration.ofMinutes(20).toMillis();
        long lock = Duration.ofHours(12).toMillis();
        long start = 10_000_000L;
        for (int i = 0; i < 5; i++) {
            repository.recordLoginFailure(id, start + i * 1_000L, window, 5, lock);
        }
        repository.updateStatus(id, 0, start + 6_000L);

        repository.clearLoginLock(id, start + 7_000L);

        User user = repository.findById(id).orElseThrow();
        assertThat(user.failedLoginCount()).isZero();
        assertThat(user.failedLoginWindowStart()).isNull();
        assertThat(user.lockedUntil()).isNull();
        assertThat(user.status()).isZero();
    }

    @Test
    void failureAfterLockExpiryStartsNewWindow() {
        long id = repository.insert("alice@example.com", "hash", "Alice", 1_000L, "USER");
        long window = Duration.ofMinutes(20).toMillis();
        long lock = Duration.ofHours(12).toMillis();
        long start = 10_000_000L;
        for (int i = 0; i < 5; i++) {
            repository.recordLoginFailure(id, start + i * 1_000L, window, 5, lock);
        }

        long afterLock = start + lock + 60_000L;
        UserRepository.LoginFailureState state = repository.recordLoginFailure(
                id, afterLock, window, 5, lock
        ).orElseThrow();

        assertThat(state.failedCount()).isEqualTo(1);
        assertThat(state.lockedUntil()).isNull();
    }
}
