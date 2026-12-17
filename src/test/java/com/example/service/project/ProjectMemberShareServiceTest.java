package com.example.service.project;

import com.example.service.auth.User;
import com.example.service.auth.UserRepository;
import com.example.service.common.ApiException;
import com.example.service.project.dto.AddProjectMemberRequest;
import com.example.service.project.dto.ProjectShareResponse;
import com.example.service.project.dto.ProjectShareStatus;
import com.example.service.project.dto.ShareProjectResponse;
import com.example.service.project.dto.UpdateProjectMemberRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.ObjectMapper;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProjectMemberShareServiceTest {

    @TempDir
    Path tempDir;

    private ProjectRepository projects;
    private ProjectShareRepository shares;
    private UserRepository users;
    private ProjectAssetStorage storage;
    private ProjectAccessService accessService;
    private ProjectMemberService memberService;
    private ProjectShareService shareService;

    @BeforeEach
    void setUp() {
        projects = mock(ProjectRepository.class);
        shares = mock(ProjectShareRepository.class);
        users = mock(UserRepository.class);
        storage = new ProjectAssetStorage(tempDir.toString());
        accessService = new ProjectAccessService(projects);
        memberService = new ProjectMemberService(projects, users);
        shareService = new ProjectShareService(projects, shares, users, storage, new ObjectMapper());
    }

    @Test
    void accessResolvesOwnerEditorViewerAndStranger() {
        Project ownerProject = project("remote-1", 7L, "client-1");
        when(projects.findById("remote-1")).thenReturn(Optional.of(ownerProject));

        assertThat(accessService.resolveById(7L, "remote-1").role()).isEqualTo("OWNER");
        assertThatThrownBy(() -> accessService.resolveById(8L, "remote-1"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        when(projects.findMemberRole("remote-1", 8L)).thenReturn(Optional.of("VIEWER"));
        assertThat(accessService.resolveById(8L, "remote-1").role()).isEqualTo("VIEWER");
    }

    @Test
    void ownerCanAddListChangeAndRemoveMemberWithOwnerProtection() {
        Project ownerProject = project("remote-1", 7L, "client-1");
        ProjectAccessService.Access ownerAccess = new ProjectAccessService.Access(ownerProject, "OWNER");
        ProjectAccessService.Access viewerAccess = new ProjectAccessService.Access(ownerProject, "VIEWER");
        User bob = new User(2L, "bob@example.com", "hash", "Bob", "USER", 1, null, 1L, 2L);
        when(users.findByEmail("bob@example.com")).thenReturn(Optional.of(bob));
        when(users.findById(2L)).thenReturn(Optional.of(bob));
        when(projects.findMember("remote-1", 2L)).thenReturn(Optional.empty());
        when(projects.listMembers("remote-1")).thenReturn(List.of(
                new ProjectMember("remote-1", 2L, "EDITOR", 10L, 10L),
                new ProjectMember("remote-1", 7L, "OWNER", 5L, 5L)
        ));
        when(users.findByIds(any())).thenReturn(List.of(bob, new User(7L, "owner@example.com", "h", "Owner", "USER", 1, null, 1L, 1L)));

        var added = memberService.add(ownerAccess, new AddProjectMemberRequest("bob@example.com", "editor"));
        assertThat(added.userId()).isEqualTo(2L);
        assertThat(added.role()).isEqualTo("EDITOR");
        verify(projects).insertMember(eq("remote-1"), eq(2L), eq("EDITOR"), anyLong());

        assertThat(memberService.list(ownerAccess))
                .extracting(m -> m.email() + ":" + m.role())
                .containsExactly("bob@example.com:EDITOR", "owner@example.com:OWNER");

        assertThatThrownBy(() -> memberService.add(viewerAccess, new AddProjectMemberRequest("bob@example.com", "EDITOR")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        when(projects.findMember("remote-1", 2L))
                .thenReturn(Optional.of(new ProjectMember("remote-1", 2L, "EDITOR", 10L, 10L)));
        memberService.updateRole(ownerAccess, 2L, new UpdateProjectMemberRequest("VIEWER"));
        verify(projects).updateMemberRole(eq("remote-1"), eq(2L), eq("VIEWER"), anyLong());

        when(projects.findMember("remote-1", 7L))
                .thenReturn(Optional.of(new ProjectMember("remote-1", 7L, "OWNER", 5L, 5L)));
        when(projects.countMembersByRole("remote-1", "OWNER")).thenReturn(1);
        assertThatThrownBy(() -> memberService.updateRole(ownerAccess, 7L, new UpdateProjectMemberRequest("VIEWER")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("至少保留一名所有者");
        assertThatThrownBy(() -> memberService.remove(ownerAccess, 7L))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("不能移除项目所有者");
        memberService.remove(ownerAccess, 2L);
        verify(projects).deleteMember("remote-1", 2L);
    }

    @Test
    void addMemberRejectsUnknownEmailAndDuplicate() {
        ProjectAccessService.Access ownerAccess = new ProjectAccessService.Access(
                project("remote-1", 7L, "client-1"), "OWNER");
        when(users.findByEmail("missing@example.com")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> memberService.add(ownerAccess, new AddProjectMemberRequest("missing@example.com", "VIEWER")))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("未找到");

        User bob = new User(2L, "bob@example.com", "hash", "Bob", "USER", 1, null, 1L, 2L);
        when(users.findByEmail("bob@example.com")).thenReturn(Optional.of(bob));
        when(projects.findMember("remote-1", 2L))
                .thenReturn(Optional.of(new ProjectMember("remote-1", 2L, "EDITOR", 10L, 10L)));
        assertThatThrownBy(() -> memberService.add(ownerAccess, new AddProjectMemberRequest("bob@example.com", "VIEWER")))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void shareCreateStoresHashedTokenAndReturnsSharePath() {
        Project project = project("remote-1", 7L, "client-1");
        ProjectAccessService.Access owner = new ProjectAccessService.Access(project, "OWNER");
        when(projects.findById("remote-1")).thenReturn(Optional.of(project));

        ProjectShareResponse created = shareService.create(owner, 24);

        assertThat(created.token()).isNotBlank().hasSizeGreaterThan(20);
        assertThat(created.sharePath()).isEqualTo("/share/" + created.token());
        assertThat(created.expiresAt()).isGreaterThan(created.createdAt());
        verify(shares).insert(eq("remote-1"), argThatHash(created.token()), anyLong(), eq(7L), anyLong());
    }

    @Test
    void viewerCannotCreateOrRevokeShare() {
        Project project = project("remote-1", 7L, "client-1");
        ProjectAccessService.Access viewer = new ProjectAccessService.Access(project, "VIEWER");
        assertThatThrownBy(() -> shareService.create(viewer, 24))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> shareService.revoke(viewer))
                .isInstanceOf(ApiException.class);
        verify(shares, never()).insert(anyString(), anyString(), any(), anyLong(), anyLong());
    }

    @Test
    void publicShareInfoValidatesTokenAndReturnsRoomSummaryAndGlb() throws Exception {
        Project project = project("remote-1", 7L, "client-1");
        Path projectDir = tempDir.resolve("remote-1");
        Files.createDirectories(projectDir);
        Files.write(projectDir.resolve("final.glb"), new byte[]{1, 2, 3});
        ProjectShare active = new ProjectShare(5L, "remote-1", "any-hash", System.currentTimeMillis() + 60_000,
                null, 2, 7L, 100L);
        when(shares.findByTokenHash(anyString())).thenReturn(Optional.of(active));
        when(projects.findById("remote-1")).thenReturn(Optional.of(project));
        when(users.findById(7L)).thenReturn(Optional.of(new User(7L, "owner@example.com", "h", "Owner", "USER", 1, null, 1L, 1L)));

        ShareProjectResponse info = shareService.publicInfo("plain-token");

        assertThat(info.name()).isEqualTo("我的家");
        assertThat(info.ownerNickname()).isEqualTo("Owner");
        assertThat(info.roomSummary().isArray()).isTrue();
        assertThat(info.roomSummary().get(0).path("name").asText()).isEqualTo("客厅");
        assertThat(info.glbUrl()).isEqualTo("/api/share/plain-token/glb");
        assertThat(info.accessCount()).isEqualTo(3);
        verify(shares).incrementAccess(5L);
        ProjectFile glb = shareService.publicGlb("plain-token");
        assertThat(glb.contentType()).isEqualTo("model/gltf-binary");
        assertThat(glb.path()).exists();
    }

    @Test
    void publicShareRejectsExpiredRevokedAndUnknownTokens() {
        when(shares.findByTokenHash(anyString())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> shareService.publicInfo("missing"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));

        when(shares.findByTokenHash(sha256("revoked-hash"))).thenReturn(Optional.of(
                new ProjectShare(1L, "remote-1", sha256("revoked-hash"), null, 100L, 0, 7L, 1L)));
        assertThatThrownBy(() -> shareService.publicInfo("revoked-hash"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.GONE));

        when(shares.findByTokenHash(sha256("expired-hash"))).thenReturn(Optional.of(
                new ProjectShare(2L, "remote-1", sha256("expired-hash"), 50L, null, 0, 7L, 1L)));
        assertThatThrownBy(() -> shareService.publicInfo("expired-hash"))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.GONE));
    }

    private static String sha256(String token) {
        try {
            return java.util.HexFormat.of().formatHex(
                    java.security.MessageDigest.getInstance("SHA-256")
                            .digest(token.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
        }
    }

    @Test
    void shareStatusAndRevokeReflectLatestShare() {
        Project project = project("remote-1", 7L, "client-1");
        ProjectAccessService.Access owner = new ProjectAccessService.Access(project, "OWNER");
        ProjectShare active = new ProjectShare(1L, "remote-1", "h", System.currentTimeMillis() + 60_000,
                null, 4, 7L, 10L);
        when(shares.findLatestByProject("remote-1")).thenReturn(Optional.of(active));
        when(shares.revokeAll(eq("remote-1"), anyLong())).thenReturn(1);

        ProjectShareStatus status = shareService.status(owner);
        assertThat(status.active()).isTrue();
        assertThat(status.accessCount()).isEqualTo(4);
        assertThat(shareService.revoke(owner)).isEqualTo(1);
    }

    private static String argThatHash(String token) {
        return org.mockito.ArgumentMatchers.argThat(hash ->
                hash != null && hash.length() == 64 && !hash.equals(token));
    }

    private static Project project(String id, long owner, String clientId) {
        return new Project(
                id, owner, clientId, "我的家", "PUBLISHED",
                "plan.png", "image/png", 800, 600, "thumbnail.png",
                "final.glb", "[{\"name\":\"客厅\",\"areaM2\":24.6,\"perimeterMm\":20000,\"source\":\"auto\"}]",
                "hash", 100L, 3, 100L, 200L, 150L
        );
    }
}
