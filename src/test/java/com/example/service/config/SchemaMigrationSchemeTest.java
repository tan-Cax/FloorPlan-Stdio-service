package com.example.service.config;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.file.Path;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class SchemaMigrationSchemeTest {

    @TempDir
    Path tempDir;

    private SingleConnectionDataSource dataSource;
    private JdbcTemplate jdbc;

    @BeforeEach
    void setUp() {
        Path database = tempDir.resolve("legacy-service-" + UUID.randomUUID() + ".db");
        dataSource = new SingleConnectionDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath(),
                true
        );
        dataSource.setDriverClassName("org.sqlite.JDBC");
        jdbc = new JdbcTemplate(dataSource);
        jdbc.execute("""
                CREATE TABLE users (
                    id            INTEGER PRIMARY KEY AUTOINCREMENT,
                    email         TEXT NOT NULL UNIQUE COLLATE NOCASE,
                    password_hash TEXT NOT NULL,
                    nickname      TEXT NOT NULL,
                    created_at    INTEGER NOT NULL,
                    updated_at    INTEGER NOT NULL
                )
                """);
        jdbc.execute("""
                CREATE TABLE projects (
                    id                 TEXT PRIMARY KEY,
                    owner_user_id      INTEGER NOT NULL,
                    client_project_id  TEXT NOT NULL,
                    name               TEXT NOT NULL,
                    status             TEXT NOT NULL DEFAULT 'PUBLISHED',
                    plan_file          TEXT,
                    plan_content_type  TEXT,
                    plan_width         INTEGER,
                    plan_height        INTEGER,
                    thumbnail_file     TEXT,
                    final_glb_file     TEXT,
                    room_summary_json  TEXT,
                    render_hash        TEXT,
                    render_updated_at  INTEGER,
                    revision           INTEGER NOT NULL DEFAULT 0,
                    created_at         INTEGER NOT NULL,
                    updated_at         INTEGER NOT NULL,
                    published_at       INTEGER,
                    UNIQUE (owner_user_id, client_project_id)
                )
                """);
        jdbc.update(
                "INSERT INTO users (email, password_hash, nickname, created_at, updated_at) VALUES (?, ?, ?, ?, ?)",
                "a@example.com", "hash", "A", 1L, 1L
        );
        jdbc.update(
                "INSERT INTO projects (id, owner_user_id, client_project_id, name, status, plan_file, " +
                        "plan_content_type, plan_width, plan_height, thumbnail_file, final_glb_file, " +
                        "room_summary_json, render_hash, render_updated_at, revision, created_at, updated_at, published_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                "remote-1", 1L, "client-1", "我的家", "PUBLISHED", "plan.png", "image/png", 800, 600,
                "thumbnail.png", "final.glb", "[{\"name\":\"客厅\",\"areaM2\":12.5}]", "hash-old", 999L,
                3, 100L, 200L, 150L
        );
    }

    @AfterEach
    void tearDown() {
        dataSource.close();
    }

    @Test
    void migratesExistingPublishedProjectIntoDefaultSchemeAndBackfillsActiveScheme() {
        new SchemaMigration(jdbc).run(null);

        Map<String, Object> scheme = jdbc.queryForMap(
                "SELECT * FROM project_schemes WHERE project_id = ?", "remote-1");
        assertThat(scheme.get("client_scheme_id")).isEqualTo("default");
        assertThat(scheme.get("name")).isEqualTo("方案1");
        assertThat(scheme.get("revision")).isEqualTo(3);
        assertThat(scheme.get("final_glb_file")).isEqualTo("final.glb");
        assertThat(scheme.get("render_hash")).isEqualTo("hash-old");
        assertThat(((Number) scheme.get("render_updated_at")).longValue()).isEqualTo(999L);
        assertThat(scheme.get("room_summary_json")).isEqualTo("[{\"name\":\"客厅\",\"areaM2\":12.5}]");
        assertThat(scheme.get("status")).isEqualTo("PUBLISHED");
        assertThat(((Number) scheme.get("published_at")).longValue()).isEqualTo(150L);

        assertThat(jdbc.queryForObject(
                "SELECT active_scheme_id FROM projects WHERE id = ?", String.class, "remote-1"))
                .isEqualTo("default");

        // 重复启动迁移保持幂等，不重复插入方案
        new SchemaMigration(jdbc).run(null);
        assertThat(jdbc.queryForObject(
                "SELECT COUNT(*) FROM project_schemes WHERE project_id = ?", Integer.class, "remote-1"))
                .isEqualTo(1);
    }
}
