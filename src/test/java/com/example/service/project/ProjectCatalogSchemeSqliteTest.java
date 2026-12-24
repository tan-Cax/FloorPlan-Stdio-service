package com.example.service.project;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectCatalogSchemeSqliteTest {

    @TempDir
    Path tempDir;

    private SingleConnectionDataSource dataSource;
    private JdbcTemplate jdbc;
    private ProjectCatalogService service;

    @BeforeEach
    void setUp() throws Exception {
        Path database = tempDir.resolve("service-" + UUID.randomUUID() + ".db");
        dataSource = new SingleConnectionDataSource(
                "jdbc:sqlite:" + database.toAbsolutePath(),
                true
        );
        dataSource.setDriverClassName("org.sqlite.JDBC");
        try (var connection = dataSource.getConnection()) {
            ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema.sql"));
        }
        jdbc = new JdbcTemplate(dataSource);
        jdbc.update(
                "INSERT INTO users (id, email, password_hash, nickname, role, status, created_at, updated_at) " +
                        "VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                7L, "a@example.com", "hash", "Owner", "USER", 1, 100L, 100L
        );
        service = new ProjectCatalogService(
                new ProjectRepository(jdbc),
                new ProjectAssetStorage(tempDir.resolve("assets").toString()),
                new ProjectSchemeRepository(jdbc)
        );
    }

    @AfterEach
    void tearDown() {
        dataSource.close();
    }

    @Test
    void syncNewProjectPersistsProjectBeforeSchemeAndPublishesMultipleSchemes() throws Exception {
        MockMultipartFile s1Glb = new MockMultipartFile(
                "finalGlb", "final.glb", "model/gltf-binary", glb(48));
        RemoteProjectResponse created = service.sync(7L, new ProjectSyncCommand(
                "client-1", "我的家", 3, 800, 600,
                png("plan.png"), null, s1Glb, "hash-s1", 111L,
                "[{\"name\":\"客厅\",\"areaM2\":12.5,\"finish\":{\"floorMaterial\":\"tile\"}}]",
                "s1", "奶油风", "暖色系"));

        String projectId = created.id();
        Map<String, Object> projectRow = jdbc.queryForMap(
                "SELECT active_scheme_id, final_glb_file, render_hash FROM projects WHERE id = ?", projectId);
        assertThat(projectRow.get("active_scheme_id")).isEqualTo("s1");
        assertThat(projectRow.get("final_glb_file")).isEqualTo("schemes/s1/final.glb");
        assertThat(projectRow.get("render_hash")).isEqualTo("hash-s1");

        List<Map<String, Object>> schemes = jdbc.queryForList(
                "SELECT * FROM project_schemes WHERE project_id = ? ORDER BY id", projectId);
        assertThat(schemes).hasSize(1);
        assertThat(schemes.get(0).get("client_scheme_id")).isEqualTo("s1");
        assertThat(schemes.get(0).get("name")).isEqualTo("奶油风");
        assertThat(schemes.get(0).get("description")).isEqualTo("暖色系");
        assertThat(schemes.get(0).get("final_glb_file")).isEqualTo("schemes/s1/final.glb");
        assertThat(schemes.get(0).get("render_hash")).isEqualTo("hash-s1");
        assertThat(schemes.get(0).get("room_summary_json").toString()).contains("客厅").contains("floorMaterial");
        assertThat(Files.exists(tempDir.resolve("assets").resolve(projectId)
                .resolve("schemes").resolve("s1").resolve("final.glb"))).isTrue();

        // 同一项目再发布第二个方案：保留第一个方案的 GLB 与摘要，只切换当前方案
        RemoteProjectResponse second = service.sync(7L, new ProjectSyncCommand(
                "client-1", "我的家", 4, 800, 600,
                png("plan.png"), null, null, null, null,
                "[{\"name\":\"极简客厅\",\"areaM2\":18.0}]",
                "s2", "极简", "黑白灰"));
        assertThat(second.id()).isEqualTo(projectId);

        List<com.example.service.project.dto.ProjectSchemeResponse> listed = service.listSchemes(7L, projectId);
        assertThat(listed).extracting(com.example.service.project.dto.ProjectSchemeResponse::schemeId)
                .containsExactly("s1", "s2");
        assertThat(listed.get(0).name()).isEqualTo("奶油风");
        assertThat(listed.get(0).finalGlbUrl()).isEqualTo("/api/projects/" + projectId + "/schemes/s1/final");
        assertThat(listed.get(0).current()).isFalse();
        assertThat(listed.get(1).name()).isEqualTo("极简");
        assertThat(listed.get(1).finalGlbUrl()).isNull();
        assertThat(listed.get(1).current()).isTrue();
        assertThat(jdbc.queryForObject(
                "SELECT active_scheme_id FROM projects WHERE id = ?", String.class, projectId))
                .isEqualTo("s2");
        assertThat(service.schemeFinalFile(7L, projectId, "s1").path()).exists();
    }

    @Test
    void legacySyncWithoutSchemeUsesDefaultSchemeAndKeepsExistingArtifact() throws Exception {
        RemoteProjectResponse created = service.sync(7L, new ProjectSyncCommand(
                "client-legacy", "旧项目", 1, 800, 600, png("plan.png"), null));
        String projectId = created.id();

        List<com.example.service.project.dto.ProjectSchemeResponse> listed = service.listSchemes(7L, projectId);
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).schemeId()).isEqualTo("default");
        assertThat(listed.get(0).name()).isEqualTo("方案1");
        assertThat(listed.get(0).current()).isTrue();

        RemoteProjectResponse updated = service.sync(7L, new ProjectSyncCommand(
                "client-legacy", "旧项目改名", 2, 800, 600, png("plan.png"), null));
        assertThat(updated.id()).isEqualTo(projectId);
        assertThat(updated.name()).isEqualTo("旧项目改名");
        listed = service.listSchemes(7L, projectId);
        assertThat(listed).hasSize(1);
        assertThat(listed.get(0).name()).isEqualTo("方案1");
        assertThat(listed.get(0).revision()).isEqualTo(2);
    }

    private MockMultipartFile png(String name) throws Exception {
        BufferedImage image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new MockMultipartFile("plan", name, "image/png", out.toByteArray());
    }

    private byte[] glb(int length) {
        byte[] bytes = new byte[length];
        bytes[0] = 'g';
        bytes[1] = 'l';
        bytes[2] = 'T';
        bytes[3] = 'F';
        bytes[4] = 2;
        bytes[8] = (byte) (length & 0xff);
        bytes[9] = (byte) ((length >> 8) & 0xff);
        bytes[10] = (byte) ((length >> 16) & 0xff);
        bytes[11] = (byte) ((length >> 24) & 0xff);
        return bytes;
    }
}
