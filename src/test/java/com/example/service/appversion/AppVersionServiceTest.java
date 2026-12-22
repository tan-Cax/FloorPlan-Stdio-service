package com.example.service.appversion;

import com.example.service.appversion.dto.AppVersionResponse;
import com.example.service.appversion.dto.LatestVersionResponse;
import com.example.service.common.ApiException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AppVersionServiceTest {

    @TempDir
    Path tempDir;

    private AppVersionRepository repository;
    private AppVersionStorage storage;
    private AppVersionService service;

    @BeforeEach
    void setUp() {
        repository = mock(AppVersionRepository.class);
        storage = new AppVersionStorage(tempDir.toString(), 1024 * 1024);
        service = new AppVersionService(repository, storage);
    }

    @Test
    void uploadValidatesAndStoresDraftWithHashes() {
        when(repository.findByPlatformAndVersionCode("android", 2))
                .thenReturn(Optional.empty(), Optional.of(stored(10L, 2, "1.1.0")), Optional.empty());
        when(repository.insert(any(AppVersion.class))).thenReturn(10L);
        when(repository.findById(10L)).thenAnswer(invocation -> Optional.of(stored(10L, 2, "1.1.0")));
        byte[] bytes = "apk-bytes".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "app.apk", null, bytes);

        AppVersionResponse response = service.upload("android", 2, " 1.1.0 ", " 修复问题 ", false, 1, file);

        assertThat(response.id()).isEqualTo(10L);
        assertThat(response.platform()).isEqualTo("android");
        assertThat(response.versionName()).isEqualTo("1.1.0");
        assertThat(response.status()).isEqualTo("DRAFT");
        assertThat(response.downloadUrl()).isNull();
        assertThat(response.sha256()).hasSize(64);
        verify(repository).insert(any(AppVersion.class));

        assertThatThrownBy(() -> service.upload("ios", 1, "1", null, false, 0, file))
                .isInstanceOf(ApiException.class).hasMessageContaining("platform");
        assertThatThrownBy(() -> service.upload("android", 2, "1", null, false, 0, file))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.CONFLICT));
        assertThatThrownBy(() -> service.upload("android", 2, "1", null, false, 3, file))
                .isInstanceOf(ApiException.class).hasMessageContaining("最低兼容版本");
        assertThatThrownBy(() -> service.upload("android", 2, "1", null, false, 0,
                new MockMultipartFile("file", "bad.zip", null, bytes)))
                .isInstanceOf(ApiException.class).hasMessageContaining(".apk");
    }

    @Test
    void publishOfflinesOthersAndDownloadOnlyForPublished() throws Exception {
        AppVersion draft = version(5L, "android", 3, "1.2.0", AppVersion.STATUS_DRAFT, false, 0, null);
        AppVersion published = version(5L, "android", 3, "1.2.0", AppVersion.STATUS_PUBLISHED, false, 0, 1000L);
        when(repository.findById(5L)).thenReturn(Optional.of(draft), Optional.of(published));

        AppVersionResponse result = service.publish(5L);

        assertThat(result.status()).isEqualTo("PUBLISHED");
        assertThat(result.downloadUrl()).isEqualTo("/api/app/version/download/5");
        verify(repository).offlineOtherPublished("android", 5L);
        verify(repository).updateStatus(eq(5L), eq("PUBLISHED"), anyLong());

        Path dir = tempDir.resolve("android/3");
        Files.createDirectories(dir);
        Files.write(dir.resolve("app.apk"), new byte[]{1, 2, 3});
        when(repository.findById(5L)).thenReturn(Optional.of(published));
        AppVersionService.ReleaseFile file = service.download(5L);
        assertThat(file.fileName()).isEqualTo("app.apk");
        assertThat(file.versionCode()).isEqualTo(3);

        AppVersion offline = version(5L, "android", 3, "1.2.0", AppVersion.STATUS_OFFLINE, false, 0, 1000L);
        when(repository.findById(5L)).thenReturn(Optional.of(offline));
        assertThatThrownBy(() -> service.download(5L))
                .isInstanceOf(ApiException.class)
                .satisfies(ex -> assertThat(((ApiException) ex).getStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void deleteRejectsPublishedAndRemovesDraft() {
        when(repository.findById(5L)).thenReturn(Optional.of(
                version(5L, "windows", 3, "1.2.0", AppVersion.STATUS_PUBLISHED, false, 0, 1000L)));
        assertThatThrownBy(() -> service.delete(5L))
                .isInstanceOf(ApiException.class).hasMessageContaining("先下线");
        verify(repository, never()).deleteById(5L);

        when(repository.findById(6L)).thenReturn(Optional.of(
                version(6L, "windows", 4, "1.3.0", AppVersion.STATUS_DRAFT, false, 0, null)));
        service.delete(6L);
        verify(repository).deleteById(6L);
    }

    @Test
    void latestComputesNormalForceAndNoUpdatePolicies() {
        when(repository.findLatestPublished("android")).thenReturn(Optional.empty());
        LatestVersionResponse none = service.latest("android", 1);
        assertThat(none.hasUpdate()).isFalse();
        assertThat(none.latest()).isNull();

        AppVersion optional = version(7L, "android", 3, "1.2.0", AppVersion.STATUS_PUBLISHED, false, 0, 1000L);
        when(repository.findLatestPublished("android")).thenReturn(Optional.of(optional));
        LatestVersionResponse update = service.latest("android", 1);
        assertThat(update.hasUpdate()).isTrue();
        assertThat(update.forceUpdate()).isFalse();
        assertThat(update.latest().downloadUrl()).isEqualTo("/api/app/version/download/7");

        LatestVersionResponse same = service.latest("android", 3);
        assertThat(same.hasUpdate()).isFalse();
        assertThat(same.forceUpdate()).isFalse();

        AppVersion forced = version(8L, "android", 4, "1.3.0", AppVersion.STATUS_PUBLISHED, true, 2, 2000L);
        when(repository.findLatestPublished("android")).thenReturn(Optional.of(forced));
        LatestVersionResponse forceByMin = service.latest("android", 1);
        assertThat(forceByMin.hasUpdate()).isTrue();
        assertThat(forceByMin.forceUpdate()).isTrue();

        AppVersion minForced = version(9L, "android", 5, "1.4.0", AppVersion.STATUS_PUBLISHED, false, 4, 3000L);
        when(repository.findLatestPublished("android")).thenReturn(Optional.of(minForced));
        assertThat(service.latest("android", 3).forceUpdate()).isTrue();
        assertThat(service.latest("android", 4).forceUpdate()).isFalse();
    }

    private static AppVersion version(
            long id, String platform, int code, String name, String status,
            boolean force, int minSupported, Long publishedAt
    ) {
        return new AppVersion(
                id, platform, code, name, "app.apk", platform + "/" + code + "/app.apk",
                "application/vnd.android.package-archive", 100, "abc123", "说明",
                force, minSupported, status, 100L, publishedAt
        );
    }

    private static AppVersion stored(long id, int code, String name) {
        return new AppVersion(
                id, "android", code, name, "app.apk", "android/" + code + "/app.apk",
                "application/vnd.android.package-archive", 120, "a".repeat(64), "修复问题",
                false, 1, AppVersion.STATUS_DRAFT, 100L, null
        );
    }
}
