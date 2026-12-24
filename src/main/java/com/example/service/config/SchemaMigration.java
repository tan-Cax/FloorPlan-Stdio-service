package com.example.service.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 轻量 SQLite 迁移：schema.sql 只负责建新表，
 * 已有库缺列时在这里补齐。
 */
@Component
@Order(1)
public class SchemaMigration implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SchemaMigration.class);

    private final JdbcTemplate jdbc;

    public SchemaMigration(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void run(ApplicationArguments args) {
        ensureColumn("users", "role", "TEXT NOT NULL DEFAULT 'USER'");
        ensureColumn("users", "status", "INTEGER NOT NULL DEFAULT 1");
        ensureColumn("users", "last_login_at", "INTEGER");
        ensureColumn("users", "failed_login_count", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn("users", "failed_login_window_start", "INTEGER");
        ensureColumn("users", "locked_until", "INTEGER");

        ensureColumn("projects", "final_glb_file", "TEXT");
        ensureColumn("projects", "room_summary_json", "TEXT");
        ensureColumn("projects", "render_hash", "TEXT");
        ensureColumn("projects", "render_updated_at", "INTEGER");
        ensureColumn("projects", "revision", "INTEGER NOT NULL DEFAULT 0");
        ensureColumn("projects", "published_at", "INTEGER");
        ensureColumn("projects", "active_scheme_id", "TEXT");

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS project_schemes (
                    id                   INTEGER PRIMARY KEY AUTOINCREMENT,
                    project_id           TEXT    NOT NULL,
                    client_scheme_id     TEXT    NOT NULL,
                    name                 TEXT    NOT NULL,
                    description          TEXT,
                    revision             INTEGER NOT NULL DEFAULT 0,
                    final_glb_file       TEXT,
                    render_hash          TEXT,
                    render_updated_at    INTEGER,
                    room_summary_json    TEXT,
                    status               TEXT    NOT NULL DEFAULT 'PUBLISHED',
                    published_at         INTEGER,
                    created_at           INTEGER NOT NULL,
                    updated_at           INTEGER NOT NULL,
                    UNIQUE (project_id, client_scheme_id),
                    FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
                )
                """);
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_project_schemes_project ON project_schemes (project_id)");
        // 旧项目回填默认方案（与 projects 现有发布物保持一致，文件仍在项目根目录）
        jdbc.execute("""
                INSERT OR IGNORE INTO project_schemes
                    (project_id, client_scheme_id, name, description, revision, final_glb_file,
                     render_hash, render_updated_at, room_summary_json, status, published_at,
                     created_at, updated_at)
                SELECT p.id, 'default', '方案1', '默认方案', p.revision, p.final_glb_file,
                       p.render_hash, p.render_updated_at, p.room_summary_json, p.status, p.published_at,
                       p.created_at, p.updated_at
                FROM projects p
                WHERE NOT EXISTS (SELECT 1 FROM project_schemes s WHERE s.project_id = p.id)
                """);
        jdbc.execute("""
                UPDATE projects SET active_scheme_id = (
                    SELECT s.client_scheme_id FROM project_schemes s
                    WHERE s.project_id = projects.id ORDER BY s.id ASC LIMIT 1
                ) WHERE active_scheme_id IS NULL OR active_scheme_id = ''
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS project_members (
                    project_id TEXT    NOT NULL,
                    user_id    INTEGER NOT NULL,
                    role       TEXT    NOT NULL DEFAULT 'VIEWER',
                    created_at INTEGER NOT NULL,
                    updated_at INTEGER NOT NULL,
                    PRIMARY KEY (project_id, user_id),
                    FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
                    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
                )
                """);
        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS project_shares (
                    id           INTEGER PRIMARY KEY AUTOINCREMENT,
                    project_id   TEXT    NOT NULL,
                    token_hash   TEXT    NOT NULL UNIQUE,
                    expires_at   INTEGER,
                    revoked_at   INTEGER,
                    access_count INTEGER NOT NULL DEFAULT 0,
                    created_by   INTEGER NOT NULL,
                    created_at   INTEGER NOT NULL,
                    FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE
                )
                """);
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_project_members_user ON project_members (user_id)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_project_shares_project ON project_shares (project_id)");
        // 旧库回填：已有项目的所有者写入 project_members，保证成员/权限统一。
        jdbc.execute("""
                INSERT OR IGNORE INTO project_members (project_id, user_id, role, created_at, updated_at)
                SELECT id, owner_user_id, 'OWNER', created_at, updated_at FROM projects
                """);

        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_users_role ON users (role)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_users_status ON users (status)");
        jdbc.execute("CREATE INDEX IF NOT EXISTS idx_users_locked_until ON users (locked_until)");
    }

    private void ensureColumn(String table, String column, String definition) {
        List<String> columns = jdbc.query(
                "PRAGMA table_info(" + table + ")",
                (rs, rowNum) -> rs.getString("name")
        );
        if (!columns.contains(column)) {
            jdbc.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            log.info("Added column {}.{}", table, column);
        }
    }
}
