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

class ProjectCatalogServiceTest {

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
    void createsProjectOnFirstSync() throws Exception {
        when(projects.findByOwnerAndClientProjectId(7L, "client-1")).thenReturn(Optional.empty());

        RemoteProjectResponse response = service.sync(
                7L,
                new ProjectSyncCommand(
                        "client-1",
                        "我的家",
                        3,
                        800,
                        600,
                        png("plan.png"),
                        null
                )
        );

        assertThat(response.name()).isEqualTo("我的家");
        assertThat(response.planWidth()).isEqualTo(800);
        assertThat(response.planHeight()).isEqualTo(600);
        assertThat(response.planUrl()).isEqualTo("/api/projects/" + response.id() + "/plan");
        assertThat(response.thumbnailUrl()).isEqualTo("/api/projects/" + response.id() + "/thumbnail");
        assertThat(Files.exists(tempDir.resolve(response.id()).resolve("plan.png"))).isTrue();
        assertThat(Files.exists(tempDir.resolve(response.id()).resolve("thumbnail.png"))).isTrue();
        verify(projects).insert(any(Project.class));
    }

    @Test
    void updatesExistingProjectWithoutChangingServerId() throws Exception {
        Project existing = new Project(
                "remote-1", 7L, "client-1", "旧名字", "PUBLISHED",
                "plan.png", "image/png", 800, 600, "thumbnail.png",
                null, null, 2, 100L, 200L, 150L
        );
        when(projects.findByOwnerAndClientProjectId(7L, "client-1"))
                .thenReturn(Optional.of(existing));

        RemoteProjectResponse response = service.sync(
                7L,
                new ProjectSyncCommand(
                        "client-1",
                        "新名字",
                        4,
                        800,
                        600,
                        png("plan.png"),
                        null
                )
        );

        assertThat(response.id()).isEqualTo("remote-1");
        assertThat(response.name()).isEqualTo("新名字");
        assertThat(response.planWidth()).isEqualTo(800);
        assertThat(response.createdAt()).isEqualTo(100L);
        verify(projects).update(any(Project.class));
    }

    @Test
    void rejectsOtherUsersProject() {
        Project project = new Project(
                "remote-1", 7L, "client-1", "我的家", "PUBLISHED",
                "plan.png", "image/png", 800, 600, null,
                null, null, 1, 100L, 200L, 150L
        );
        when(projects.findById("remote-1")).thenReturn(Optional.of(project));

        assertThatThrownBy(() -> service.detail(8L, "remote-1"))
                .isInstanceOf(ApiException.class)
                .hasMessage("无权访问该项目");
    }

    @Test
    void rejectsInvalidPlanFile() {
        MockMultipartFile invalid = new MockMultipartFile(
                "plan",
                "plan.gif",
                "image/gif",
                new byte[]{1, 2, 3}
        );

        assertThatThrownBy(() -> service.sync(
                7L,
                new ProjectSyncCommand("client-1", "我的家", 1, null, null, invalid, null)
        ))
                .isInstanceOf(ApiException.class)
                .hasMessage("户型图仅支持 JPG、PNG");
    }

    private MockMultipartFile png(String name) throws Exception {
        BufferedImage image = new BufferedImage(800, 600, BufferedImage.TYPE_INT_RGB);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ImageIO.write(image, "png", out);
        return new MockMultipartFile("plan", name, "image/png", out.toByteArray());
    }
}
