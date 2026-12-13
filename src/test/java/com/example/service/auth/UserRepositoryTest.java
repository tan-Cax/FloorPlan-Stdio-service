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
}
