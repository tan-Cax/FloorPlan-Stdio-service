-- ============================================================================
--  service 本地 SQLite 数据库
--  说明：
--    1. 用户密码只存 BCrypt 哈希；
--    2. 会话只存 token 的 SHA-256 哈希，不存明文 cookie；
--    3. 所有时间字段为 epoch millis（UTC），便于比较。
-- ============================================================================

PRAGMA journal_mode = WAL;
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS users (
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
);

CREATE TABLE IF NOT EXISTS sessions (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    token_hash    TEXT    NOT NULL UNIQUE,
    user_id       INTEGER NOT NULL,
    created_at    INTEGER NOT NULL,
    expires_at    INTEGER NOT NULL,
    last_seen_at  INTEGER,
    revoked_at    INTEGER,
    user_agent    TEXT,
    ip            TEXT,
    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_sessions_user_id
    ON sessions (user_id);

CREATE INDEX IF NOT EXISTS idx_sessions_expires_at
    ON sessions (expires_at);

-- ============================================================================
--  用户项目目录：服务器只存元数据、户型图和最终效果，不存标注/场景
-- ============================================================================

CREATE TABLE IF NOT EXISTS projects (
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
    active_scheme_id   TEXT,
    FOREIGN KEY (owner_user_id) REFERENCES users (id) ON DELETE CASCADE,
    UNIQUE (owner_user_id, client_project_id)
);

CREATE INDEX IF NOT EXISTS idx_projects_owner_updated
    ON projects (owner_user_id, updated_at);

-- ============================================================================
--  多装修方案：同一 PC 项目可发布多个方案，各有摘要与 GLB
-- ============================================================================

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
);

CREATE INDEX IF NOT EXISTS idx_project_schemes_project
    ON project_schemes (project_id);

-- ============================================================================
--  项目成员与角色：OWNER / EDITOR / VIEWER（FR-10）
-- ============================================================================

CREATE TABLE IF NOT EXISTS project_members (
    project_id TEXT    NOT NULL,
    user_id    INTEGER NOT NULL,
    role       TEXT    NOT NULL DEFAULT 'VIEWER',
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    PRIMARY KEY (project_id, user_id),
    FOREIGN KEY (project_id) REFERENCES projects (id) ON DELETE CASCADE,
    FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_project_members_user
    ON project_members (user_id);

-- ============================================================================
--  只读分享链接：仅保存 token 的 SHA-256 哈希（FR-08 / FR-10）
-- ============================================================================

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
);

CREATE INDEX IF NOT EXISTS idx_project_shares_project
    ON project_shares (project_id);

-- ============================================================================
--  客户端版本管理（Android APK / PC 更新包）
-- ============================================================================

CREATE TABLE IF NOT EXISTS app_versions (
    id                      INTEGER PRIMARY KEY AUTOINCREMENT,
    platform                TEXT    NOT NULL,
    version_code            INTEGER NOT NULL,
    version_name            TEXT    NOT NULL,
    file_name               TEXT    NOT NULL,
    storage_path            TEXT    NOT NULL,
    content_type            TEXT    NOT NULL,
    size_bytes              INTEGER NOT NULL,
    sha256                  TEXT    NOT NULL,
    release_notes           TEXT,
    force_update            INTEGER NOT NULL DEFAULT 0,
    min_supported_version   INTEGER NOT NULL DEFAULT 0,
    status                  TEXT    NOT NULL DEFAULT 'DRAFT',
    created_at              INTEGER NOT NULL,
    published_at            INTEGER,
    UNIQUE (platform, version_code)
);

CREATE INDEX IF NOT EXISTS idx_app_versions_platform_status
    ON app_versions (platform, status, version_code);
