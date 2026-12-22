package com.example.service.appversion;

import com.example.service.common.ApiException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AppVersionStorageTest {

    @TempDir
    Path tempDir;

    @Test
    void savesApkAndComputesSha256() throws Exception {
        AppVersionStorage storage = new AppVersionStorage(tempDir.toString(), 1024 * 1024);
        byte[] bytes = "fake-apk-content".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile(
                "file", "FloorPlan-mobile-1.1.0.apk",
                "application/vnd.android.package-archive", bytes);

        AppVersionStorage.StoredRelease stored = storage.save("android", 2, file);

        assertThat(stored.fileName()).isEqualTo("FloorPlan-mobile-1.1.0.apk");
        assertThat(stored.storagePath()).isEqualTo("android/2/FloorPlan-mobile-1.1.0.apk");
        assertThat(stored.contentType()).isEqualTo("application/vnd.android.package-archive");
        assertThat(stored.sizeBytes()).isEqualTo(bytes.length);
        assertThat(stored.sha256()).isEqualTo(sha256(bytes));
        Path saved = storage.resolve(stored.storagePath());
        assertThat(saved).exists();
        assertThat(Files.readAllBytes(saved)).isEqualTo(bytes);
    }

    @Test
    void sanitizesTraversalFileNameAndRejectsWrongExtension() throws Exception {
        AppVersionStorage storage = new AppVersionStorage(tempDir.toString(), 1024 * 1024);
        MockMultipartFile windowsPackage = new MockMultipartFile(
                "file", "../../evil.zip", "application/zip", new byte[]{1, 2, 3});
        AppVersionStorage.StoredRelease stored = storage.save("windows", 101, windowsPackage);
        assertThat(stored.fileName()).isEqualTo("evil.zip");
        assertThat(storage.resolve(stored.storagePath()).startsWith(tempDir)).isTrue();

        MockMultipartFile wrong = new MockMultipartFile(
                "file", "malware.exe", "application/octet-stream", new byte[]{1, 2, 3});
        assertThatThrownBy(() -> storage.save("android", 3, wrong))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining(".apk");

        MockMultipartFile empty = new MockMultipartFile("file", "empty.apk", null, new byte[0]);
        assertThatThrownBy(() -> storage.save("android", 4, empty))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void rejectsOversizedPackage() {
        AppVersionStorage storage = new AppVersionStorage(tempDir.toString(), 1024 * 1024);
        byte[] large = new byte[1024 * 1024 + 1];
        MockMultipartFile file = new MockMultipartFile("file", "big.apk", null, large);
        assertThatThrownBy(() -> storage.save("android", 5, file))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("过大");
    }

    private static String sha256(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }
}
