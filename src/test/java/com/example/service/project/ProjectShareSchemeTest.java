package com.example.service.project;

import com.example.service.auth.User;
import com.example.service.auth.UserRepository;
import com.example.service.project.dto.ShareProjectResponse;
import com.example.service.project.dto.ShareSchemeResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ProjectShareSchemeTest {

    @TempDir
    Path tempDir;

    private ProjectRepository projects;
    private ProjectShareRepository shares;
    private UserRepository users;
    private ProjectSchemeRepository schemeRepository;
    private ProjectShareService service;
    private Path s1Glb;

    @BeforeEach
    void setUp() throws Exception {
        projects = mock(ProjectRepository.class);
        shares = mock(ProjectShareRepository.class);
        users = mock(UserRepository.class);
        schemeRepository = mock(ProjectSchemeRepository.class);
        service = new ProjectShareService(
                projects, shares, users, new ProjectAssetStorage(tempDir.toString()),
                new ObjectMapper(), schemeRepository
        );

        ProjectShare share = new ProjectShare(
                5L, "remote-1", sha256("plain"), System.currentTimeMillis() + 3_600_000L,
                null, 2, 7L, 100L
        );
        Project project = new Project(
                "remote-1", 7L, "client-1", "我的家", "PUBLISHED",
                "plan.png", "image/png", 800, 600, "thumbnail.png",
                "schemes/s1/final.glb",
                "[{\"name\":\"当前房间\",\"areaM2\":12.5}]",
                "hash-s1", 300L, 4, 100L, 300L, 150L
        );
        ProjectScheme s1 = new ProjectScheme(
                1L, "remote-1", "s1", "奶油风", "暖色", 4,
                "schemes/s1/final.glb", "hash-s1", 300L,
                "[{\"name\":\"客厅\",\"areaM2\":12.5,\"finish\":{\"floor\":\"tile\"}}]",
                "PUBLISHED", 150L, 100L, 300L
        );
        ProjectScheme s2 = new ProjectScheme(
                2L, "remote-1", "s2", "极简", "", 2,
                "schemes/s2/final.glb", "hash-s2", 400L,
                "[{\"name\":\"起居室\",\"areaM2\":18.0}]",
                "PUBLISHED", 200L, 120L, 400L
        );
        when(shares.findByTokenHash(sha256("plain"))).thenReturn(Optional.of(share));
        when(projects.findById("remote-1")).thenReturn(Optional.of(project));
        when(projects.findActiveSchemeId("remote-1")).thenReturn(Optional.of("s1"));
        when(users.findById(7L)).thenReturn(Optional.of(new User(
                7L, "a@example.com", "hash", "Owner", "USER", 1, 1L, 1L, 1L)));
        when(schemeRepository.findByProjectId("remote-1")).thenReturn(List.of(s1, s2));
        when(schemeRepository.findByProjectIdAndClientSchemeId("remote-1", "s1"))
                .thenReturn(Optional.of(s1));
        when(schemeRepository.findByProjectIdAndClientSchemeId("remote-1", "s2"))
                .thenReturn(Optional.of(s2));

        Path projectDir = tempDir.resolve("remote-1");
        Files.createDirectories(projectDir.resolve("schemes").resolve("s1"));
        Files.createDirectories(projectDir.resolve("schemes").resolve("s2"));
        s1Glb = projectDir.resolve("schemes").resolve("s1").resolve("final.glb");
        Files.write(s1Glb, new byte[]{'g', 'l', 'T', 'F', 2, 0, 0, 0});
        Files.write(projectDir.resolve("schemes").resolve("s2").resolve("final.glb"),
                new byte[]{'g', 'l', 'T', 'F', 2, 0, 0, 0, 9});
    }

    @Test
    void publicInfoIncludesAllPublishedSchemesWithRoomsAndGlbRoutes() {
        ShareProjectResponse response = service.publicInfo("plain");

        assertThat(response.schemes()).hasSize(2);
        ShareSchemeResponse first = response.schemes().get(0);
        assertThat(first.schemeId()).isEqualTo("s1");
        assertThat(first.name()).isEqualTo("奶油风");
        assertThat(first.description()).isEqualTo("暖色");
        assertThat(first.glbUrl()).isEqualTo("/api/share/plain/schemes/s1/glb");
        assertThat(first.current()).isTrue();
        assertThat(first.roomSummary().get(0).path("name").asText()).isEqualTo("客厅");
        assertThat(first.roomSummary().get(0).path("finish").path("floor").asText()).isEqualTo("tile");

        ShareSchemeResponse second = response.schemes().get(1);
        assertThat(second.schemeId()).isEqualTo("s2");
        assertThat(second.name()).isEqualTo("极简");
        assertThat(second.glbUrl()).isEqualTo("/api/share/plain/schemes/s2/glb");
        assertThat(second.current()).isFalse();
        assertThat(second.roomSummary().get(0).path("areaM2").asDouble()).isEqualTo(18.0);
    }

    @Test
    void publicSchemeGlbReturnsThatSchemesOwnModelAndControllerServesIt() throws Exception {
        ProjectFile file = service.publicSchemeGlb("plain", "s1");
        assertThat(file.path()).isEqualTo(s1Glb);
        assertThat(file.contentType()).isEqualTo("model/gltf-binary");

        PublicShareController controller = new PublicShareController(service);
        ResponseEntity<Resource> response = controller.schemeGlb("plain", "s1");
        assertThat(response.getHeaders().getFirst(HttpHeaders.CONTENT_DISPOSITION))
                .isEqualTo("attachment; filename=\"model.glb\"");
        assertThat(response.getBody().getInputStream().readAllBytes()).hasSize(8);
    }

    private static String sha256(String token) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }
}
