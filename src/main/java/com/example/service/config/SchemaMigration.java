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
