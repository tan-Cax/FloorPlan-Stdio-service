package com.example.service.auth;

import com.example.service.auth.Session;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SessionRepositoryTest {

    @TempDir
    Path tempDir;

    private SingleConnectionDataSource dataSource;
    private JdbcTemplate jdbc;
    private SessionRepository repository;

    @BeforeEach
    void setUp() {
        Path database = tempDir.resolve("sessions-" + UUID.randomUUID() + ".db");
        dataSource = new SingleConnectionDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath(),
                true
        );
        dataSource.setDriverClassName("org.sqlite.JDBC");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("PRAGMA foreign_keys = ON");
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
                    ip           TEXT,
                    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
                )
                """);
        insertUser("alice@example.com");
        insertUser("bob@example.com");
        repository = new SessionRepository(jdbc);
    }

    @AfterEach
    void tearDown() {
        dataSource.close();
    }

    @Test
    void insertAndFindActiveSessionMapsAllFields() {
        repository.insert("hash-1", 1L, 1_000L, 2_000L, "JUnit", "127.0.0.1");

        Session session = repository.findActive("hash-1", 1_500L).orElseThrow();

        assertThat(session.tokenHash()).isEqualTo("hash-1");
        assertThat(session.userId()).isEqualTo(1L);
        assertThat(session.createdAt()).isEqualTo(1_000L);
        assertThat(session.expiresAt()).isEqualTo(2_000L);
        assertThat(session.lastSeenAt()).isEqualTo(1_000L);
        assertThat(session.revokedAt()).isNull();
        assertThat(session.userAgent()).isEqualTo("JUnit");
        assertThat(session.ip()).isEqualTo("127.0.0.1");
    }

    @Test
    void findActiveSessionRejectsExpiredOrUnknownTokens() {
        repository.insert("hash-1", 1L, 1_000L, 2_000L, "JUnit", "127.0.0.1");

        assertThat(repository.findActive("hash-1", 2_000L)).isEmpty();
        assertThat(repository.findActive("unknown", 1_500L)).isEmpty();
    }

    @Test
    void touchUpdatesLastSeenAt() {
        repository.insert("hash-1", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");
        long id = repository.findActive("hash-1", 1_500L).orElseThrow().id();

        repository.touch(id, 3_000L);

        assertThat(repository.findActive("hash-1", 3_000L).orElseThrow().lastSeenAt())
                .isEqualTo(3_000L);
    }

    @Test
    void revokeMarksOnlyActiveSessionAndIsIdempotent() {
        repository.insert("hash-1", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");

        repository.revoke("hash-1", 2_000L);
        repository.revoke("hash-1", 3_000L);

        assertThat(repository.findActive("hash-1", 2_500L)).isEmpty();
        assertThat(jdbc.queryForObject(
                "SELECT revoked_at FROM sessions WHERE token_hash = ?",
                Long.class,
                "hash-1"
        )).isEqualTo(2_000L);
    }

    @Test
    void revokeAllForUserOnlyRevokesThatUsersActiveSessions() {
        repository.insert("hash-1", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");
        repository.insert("hash-2", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");
        repository.insert("hash-3", 2L, 1_000L, 10_000L, "JUnit", "127.0.0.1");

        assertThat(repository.revokeAllForUser(1L, 2_000L)).isEqualTo(2);
        assertThat(repository.revokeAllForUser(1L, 3_000L)).isZero();

        assertThat(repository.findActive("hash-1", 2_500L)).isEmpty();
        assertThat(repository.findActive("hash-2", 2_500L)).isEmpty();
        assertThat(repository.findActive("hash-3", 2_500L)).isPresent();
    }

    @Test
    void revokeByIdReportsWhetherAnActiveSessionWasUpdated() {
        repository.insert("hash-1", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");
        long id = repository.findActive("hash-1", 1_500L).orElseThrow().id();

        assertThat(repository.revokeById(id, 2_000L)).isEqualTo(1);
        assertThat(repository.revokeById(id, 3_000L)).isZero();
        assertThat(repository.findActive("hash-1", 2_500L)).isEmpty();
    }

    @Test
    void deleteExpiredRemovesOnlyExpiredSessions() {
        repository.insert("expired", 1L, 1_000L, 2_000L, "JUnit", "127.0.0.1");
        repository.insert("active", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");

        assertThat(repository.deleteExpired(2_500L)).isEqualTo(1);

        assertThat(repository.countAll()).isEqualTo(1);
        assertThat(repository.findActive("active", 2_500L)).isPresent();
        assertThat(repository.findActive("expired", 2_500L)).isEmpty();
    }

    @Test
    void countsAllAndActiveSessions() {
        repository.insert("active", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");
        repository.insert("expired", 1L, 1_000L, 2_000L, "JUnit", "127.0.0.1");
        repository.insert("revoked", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");
        long revokedId = repository.findActive("revoked", 1_500L).orElseThrow().id();
        repository.revokeById(revokedId, 1_500L);

        assertThat(repository.countAll()).isEqualTo(3);
        assertThat(repository.countActive(2_500L)).isEqualTo(1);
    }

    @Test
    void findActivePageOrdersByLastSeenAndAppliesPaging() {
        repository.insert("old", 1L, 1_000L, 10_000L, "JUnit", "127.0.0.1");
        repository.insert("middle", 1L, 2_000L, 10_000L, "JUnit", "127.0.0.1");
        repository.insert("new", 2L, 3_000L, 10_000L, "JUnit", "127.0.0.1");
        repository.insert("expired", 2L, 4_000L, 5_000L, "JUnit", "127.0.0.1");

        List<Session> firstPage = repository.findActivePage(6_000L, 2, 0);
        List<Session> secondPage = repository.findActivePage(6_000L, 2, 2);

        assertThat(firstPage).extracting(Session::tokenHash)
                .containsExactly("new", "middle");
        assertThat(secondPage).extracting(Session::tokenHash)
                .containsExactly("old");
    }

    private void insertUser(String email) {
        jdbc.update(
                "INSERT INTO users " +
                        "(email, password_hash, nickname, role, status, created_at, updated_at) " +
                        "VALUES (?, 'hash', ?, 'USER', 1, 1, 1)",
                email,
                email.substring(0, email.indexOf('@'))
        );
    }
}
