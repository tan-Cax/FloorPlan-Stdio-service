package com.example.service.project;

import com.example.service.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectCatalogSchemeTest {

    @TempDir
    Path tempDir;

    private ProjectRepository projects;
    private ProjectSchemeRepository schemeRepository;
    private ProjectCatalogService service;

    @BeforeEach
    void setUp() {
        projects = mock(ProjectRepository.class);
        schemeRepository = mock(ProjectSchemeRepository.class);
        service = new ProjectCatalogService(projects, new ProjectAssetStorage(tempDir.toString()), schemeRepository);
    }

    @Test
    void syncWithSchemeStoresGlbUnderSchemeDirectoryAndActivatesScheme() throws Exception {
        when(projects.findByOwnerAndClientProjectId(7L, "client-1")).thenReturn(Optional.empty());
        MockMultipartFile finalGlb = new MockMultipartFile(
                "finalGlb", "final.glb", "model/gltf-binary", glb(64));

        RemoteProjectResponse response = service.sync(7L, new ProjectSyncCommand(
                "client-1", "我的家", 5, 800, 600,
                png("plan.png"), null, finalGlb, "hash-s1", 123456L,
                "[{\"name\":\"客厅\",\"areaM2\":12.5}]",
                "s1", "奶油风", "暖色系"));

        assertThat(response.finalGlbUrl()).isEqualTo("/api/projects/" + response.id() + "/final");
        assertThat(response.renderHash()).isEqualTo("hash-s1");
        assertThat(Files.exists(tempDir.resolve(response.id()).resolve("schemes").resolve("s1").resolve("final.glb")))
                .isTrue();

        ArgumentCaptor<ProjectScheme> schemeCaptor = ArgumentCaptor.forClass(ProjectScheme.class);
        verify(schemeRepository).insert(schemeCaptor.capture());
        ProjectScheme inserted = schemeCaptor.getValue();
        assertThat(inserted.projectId()).isEqualTo(response.id());
        assertThat(inserted.clientSchemeId()).isEqualTo("s1");
        assertThat(inserted.name()).isEqualTo("奶油风");
        assertThat(inserted.description()).isEqualTo("暖色系");
        assertThat(inserted.revision()).isEqualTo(5);
        assertThat(inserted.finalGlbFile()).isEqualTo("schemes/s1/final.glb");
        assertThat(inserted.renderHash()).isEqualTo("hash-s1");
        assertThat(inserted.renderUpdatedAt()).isEqualTo(123456L);
        assertThat(inserted.roomSummaryJson()).contains("客厅");
        assertThat(inserted.status()).isEqualTo("PUBLISHED");
        assertThat(inserted.publishedAt()).isNotNull();

        ArgumentCaptor<Project> projectCaptor = ArgumentCaptor.forClass(Project.class);
        verify(projects).insert(projectCaptor.capture());
        assertThat(projectCaptor.getValue().finalGlbFile()).isEqualTo("schemes/s1/final.glb");
        verify(projects).updateActiveScheme(eq(response.id()), eq("s1"), anyLong());
    }

    @Test
    void syncLegacyClientKeepsExistingDefaultSchemeNameAndRenderWhenAbsent() throws Exception {
        Project existing = new Project(
                "remote-1", 7L, "client-1", "旧名字", "PUBLISHED",
                "plan.png", "image/png", 800, 600, "thumbnail.png",
                "final.glb", "[{\"name\":\"旧房间\",\"areaM2\":9}]", "old-hash", 111L,
                2, 100L, 200L, 150L
        );
        ProjectScheme defaultScheme = new ProjectScheme(
                1L, "remote-1", "default", "旧方案名", "旧说明", 2,
                "final.glb", "old-hash", 111L, "[{\"name\":\"旧房间\",\"areaM2\":9}]",
                "PUBLISHED", 150L, 100L, 200L
        );
        when(projects.findByOwnerAndClientProjectId(7L, "client-1")).thenReturn(Optional.of(existing));
        when(schemeRepository.findByProjectIdAndClientSchemeId("remote-1", "default"))
                .thenReturn(Optional.of(defaultScheme));

        RemoteProjectResponse response = service.sync(7L, new ProjectSyncCommand(
                "client-1", "新名字", 3, 800, 600, png("plan.png"), null));

        assertThat(response.id()).isEqualTo("remote-1");
        assertThat(response.finalGlbUrl()).isEqualTo("/api/projects/remote-1/final");
        assertThat(response.renderHash()).isEqualTo("old-hash");

        ArgumentCaptor<ProjectScheme> schemeCaptor = ArgumentCaptor.forClass(ProjectScheme.class);
        verify(schemeRepository).update(schemeCaptor.capture());
        ProjectScheme updated = schemeCaptor.getValue();
        assertThat(updated.clientSchemeId()).isEqualTo("default");
        assertThat(updated.name()).isEqualTo("旧方案名");
        assertThat(updated.description()).isEqualTo("旧说明");
        assertThat(updated.finalGlbFile()).isEqualTo("final.glb");
        assertThat(updated.roomSummaryJson()).contains("旧房间");
        assertThat(updated.revision()).isEqualTo(3);

        ArgumentCaptor<Project> projectCaptor = ArgumentCaptor.forClass(Project.class);
        verify(projects).update(projectCaptor.capture());
        assertThat(projectCaptor.getValue().finalGlbFile()).isEqualTo("final.glb");
        assertThat(projectCaptor.getValue().renderHash()).isEqualTo("old-hash");
        verify(projects).updateActiveScheme(eq("remote-1"), eq("default"), anyLong());
    }

    @Test
    void listsSchemesWithActiveFlagAndGlbRoutes() {
        Project project = project();
        ProjectScheme s1 = new ProjectScheme(
                1L, "remote-1", "s1", "奶油风", "暖色", 4,
                "schemes/s1/final.glb", "hash-s1", 300L, "[]",
                "PUBLISHED", 150L, 100L, 300L
        );
        ProjectScheme s2 = new ProjectScheme(
                2L, "remote-1", "s2", "极简", "", 1,
                null, null, null, null,
                "PUBLISHED", 200L, 120L, 200L
        );
        when(projects.findById("remote-1")).thenReturn(Optional.of(project));
        when(projects.findActiveSchemeId("remote-1")).thenReturn(Optional.of("s1"));
        when(schemeRepository.findByProjectId("remote-1")).thenReturn(List.of(s1, s2));

        List<com.example.service.project.dto.ProjectSchemeResponse> schemes =
                service.listSchemes(7L, "remote-1");

        assertThat(schemes).hasSize(2);
        assertThat(schemes.get(0).schemeId()).isEqualTo("s1");
        assertThat(schemes.get(0).name()).isEqualTo("奶油风");
        assertThat(schemes.get(0).finalGlbUrl()).isEqualTo("/api/projects/remote-1/schemes/s1/final");
        assertThat(schemes.get(0).renderHash()).isEqualTo("hash-s1");
        assertThat(schemes.get(0).current()).isTrue();
        assertThat(schemes.get(1).schemeId()).isEqualTo("s2");
        assertThat(schemes.get(1).finalGlbUrl()).isNull();
        assertThat(schemes.get(1).current()).isFalse();
    }

    @Test
    void downloadsSchemeGlbAndRejectsUnknownScheme() throws Exception {
        when(projects.findById("remote-1")).thenReturn(Optional.of(project()));
        ProjectScheme s1 = new ProjectScheme(
                1L, "remote-1", "s1", "奶油风", "", 4,
                "schemes/s1/final.glb", "hash-s1", 300L, "[]",
                "PUBLISHED", 150L, 100L, 300L
        );
        Path glbPath = tempDir.resolve("remote-1").resolve("schemes").resolve("s1").resolve("final.glb");
        Files.createDirectories(glbPath.getParent());
        Files.write(glbPath, glb(40));
        when(schemeRepository.findByProjectIdAndClientSchemeId("remote-1", "s1"))
                .thenReturn(Optional.of(s1));

        ProjectFile file = service.schemeFinalFile(7L, "remote-1", "s1");

        assertThat(file.path()).isEqualTo(glbPath);
        assertThat(file.contentType()).isEqualTo("model/gltf-binary");
        assertThat(file.fileName()).isEqualTo("model.glb");

        when(schemeRepository.findByProjectIdAndClientSchemeId("remote-1", "missing"))
                .thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.schemeFinalFile(7L, "remote-1", "missing"))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("方案不存在");
    }

    private Project project() {
        return new Project(
                "remote-1", 7L, "client-1", "我的家", "PUBLISHED",
                "plan.png", "image/png", 800, 600, "thumbnail.png",
                "schemes/s1/final.glb", "[]", "hash-s1", 300L,
                4, 100L, 300L, 150L
        );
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
