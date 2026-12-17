package com.example.service.project;

import com.example.service.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectRenderSyncTest {

    @TempDir
    Path tempDir;

    private ProjectRepository projects;
    private ProjectCatalogService service;

    @BeforeEach
    void setUp() {
        projects = mock(ProjectRepository.class);
        service = new ProjectCatalogService(projects, new ProjectAssetStorage(tempDir.toString()));
    }

    @Test
    void syncStoresFinalGlbAndRenderMetadata() throws Exception {
        when(projects.findByOwnerAndClientProjectId(7L, "client-1")).thenReturn(Optional.empty());
        byte[] glb = glb(64);
        MockMultipartFile finalGlb = new MockMultipartFile(
                "finalGlb", "final.glb", "model/gltf-binary", glb);

        RemoteProjectResponse response = service.sync(7L, new ProjectSyncCommand(
                "client-1", "我的家", 5, 800, 600,
                png("plan.png"), null, finalGlb, "hash-1", 123456L));

        assertThat(response.finalGlbUrl()).isEqualTo("/api/projects/" + response.id() + "/final");
        assertThat(response.renderHash()).isEqualTo("hash-1");
        assertThat(response.renderUpdatedAt()).isEqualTo(123456L);
        assertThat(Files.exists(tempDir.resolve(response.id()).resolve("final.glb"))).isTrue();
        verify(projects).insert(any(Project.class));
    }

    @Test
    void syncWithoutFinalGlbKeepsExistingRenderArtifact() throws Exception {
        Project existing = new Project(
                "remote-1", 7L, "client-1", "旧名字", "PUBLISHED",
                "plan.png", "image/png", 800, 600, "thumbnail.png",
                "final.glb", null, "old-hash", 111L,
                2, 100L, 200L, 150L);
        when(projects.findByOwnerAndClientProjectId(7L, "client-1"))
                .thenReturn(Optional.of(existing));

        RemoteProjectResponse response = service.sync(7L, new ProjectSyncCommand(
                "client-1", "新名字", 3, 800, 600, png("plan.png"), null));

        assertThat(response.id()).isEqualTo("remote-1");
        assertThat(response.finalGlbUrl()).isEqualTo("/api/projects/remote-1/final");
        assertThat(response.renderHash()).isEqualTo("old-hash");
        assertThat(response.renderUpdatedAt()).isEqualTo(111L);
        verify(projects).update(any(Project.class));
    }

    @Test
    void syncRejectsInvalidGlb() throws Exception {
        when(projects.findByOwnerAndClientProjectId(7L, "client-1")).thenReturn(Optional.empty());
        MockMultipartFile invalid = new MockMultipartFile(
                "finalGlb", "final.glb", "model/gltf-binary", "not-a-valid-glb-file-header".getBytes());

        assertThatThrownBy(() -> service.sync(7L, new ProjectSyncCommand(
                "client-1", "我的家", 1, 800, 600,
                png("plan.png"), null, invalid, "hash-x", 1L)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("GLB");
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
