package com.example.service.appversion;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public class AppVersionRepository {

    private static final RowMapper<AppVersion> ROW_MAPPER = (rs, rowNum) -> {
        long publishedAtValue = rs.getLong("published_at");
        Long publishedAt = rs.wasNull() ? null : publishedAtValue;
        return new AppVersion(
                rs.getLong("id"),
                rs.getString("platform"),
                rs.getInt("version_code"),
                rs.getString("version_name"),
                rs.getString("file_name"),
                rs.getString("storage_path"),
                rs.getString("content_type"),
                rs.getLong("size_bytes"),
                rs.getString("sha256"),
                rs.getString("release_notes"),
                rs.getInt("force_update") == 1,
                rs.getInt("min_supported_version"),
                rs.getString("status"),
                rs.getLong("created_at"),
                publishedAt
        );
    };

    private final JdbcTemplate jdbc;

    public AppVersionRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<AppVersion> findAll(String platform) {
        if (platform == null || platform.isBlank()) {
            return jdbc.query(
                    "SELECT * FROM app_versions ORDER BY created_at DESC, id DESC",
                    ROW_MAPPER
            );
        }
        return jdbc.query(
                "SELECT * FROM app_versions WHERE platform = ? ORDER BY version_code DESC, id DESC",
                ROW_MAPPER,
                platform
        );
    }

    public Optional<AppVersion> findById(long id) {
        return jdbc.query(
                "SELECT * FROM app_versions WHERE id = ?",
                ROW_MAPPER,
                id
        ).stream().findFirst();
    }

    public Optional<AppVersion> findByPlatformAndVersionCode(String platform, int versionCode) {
        return jdbc.query(
                "SELECT * FROM app_versions WHERE platform = ? AND version_code = ?",
                ROW_MAPPER,
                platform,
                versionCode
        ).stream().findFirst();
    }

    public Optional<AppVersion> findLatestPublished(String platform) {
        return jdbc.query(
                "SELECT * FROM app_versions WHERE platform = ? AND status = 'PUBLISHED' " +
                        "ORDER BY version_code DESC LIMIT 1",
                ROW_MAPPER,
                platform
        ).stream().findFirst();
    }

    public long insert(AppVersion version) {
        jdbc.update(
                "INSERT INTO app_versions " +
                        "(platform, version_code, version_name, file_name, storage_path, content_type, " +
                        "size_bytes, sha256, release_notes, force_update, min_supported_version, " +
                        "status, created_at, published_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                version.platform(),
                version.versionCode(),
                version.versionName(),
                version.fileName(),
                version.storagePath(),
                version.contentType(),
                version.sizeBytes(),
                version.sha256(),
                version.releaseNotes(),
                version.forceUpdate() ? 1 : 0,
                version.minSupportedVersion(),
                version.status(),
                version.createdAt(),
                version.publishedAt()
        );
        Long id = jdbc.queryForObject("SELECT last_insert_rowid()", Long.class);
        return id == null ? 0L : id;
    }

    public void updateStatus(long id, String status, Long publishedAt) {
        jdbc.update(
                "UPDATE app_versions SET status = ?, published_at = ? WHERE id = ?",
                status,
                publishedAt,
                id
        );
    }

    public void offlineOtherPublished(String platform, long keepId) {
        jdbc.update(
                "UPDATE app_versions SET status = 'OFFLINE' " +
                        "WHERE platform = ? AND status = 'PUBLISHED' AND id <> ?",
                platform,
                keepId
        );
    }

    public void deleteById(long id) {
        jdbc.update("DELETE FROM app_versions WHERE id = ?", id);
    }
}
