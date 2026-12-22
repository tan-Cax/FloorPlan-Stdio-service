package com.example.service.appversion;

import com.example.service.common.ApiException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.Set;

@Component
public class AppVersionStorage {

    private static final Set<String> ANDROID_EXTENSIONS = Set.of("apk");
    private static final Set<String> WINDOWS_EXTENSIONS = Set.of("zip", "exe", "msi", "7z");

    private final Path root;
    private final long maxBytes;

    public AppVersionStorage(
            @Value("${app.release.root:./data/releases}") String root,
            @Value("${app.release.max-bytes:209715200}") long maxBytes
    ) {
        this.root = Paths.get(root).toAbsolutePath().normalize();
        this.maxBytes = Math.max(1024 * 1024, maxBytes);
    }

    public StoredRelease save(String platform, int versionCode, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("请选择安装包文件");
        }
        String rawName = file.getOriginalFilename();
        String safeName = sanitizeFileName(rawName == null ? "" : rawName);
        String extension = extensionOf(safeName);
        if (!isAllowedExtension(platform, extension)) {
            throw ApiException.badRequest(
                    "android".equals(platform) ? "Android 版本仅支持 .apk 安装包" : "PC 版本仅支持 .zip / .exe / .msi / .7z 更新包"
            );
        }
        if (file.getSize() > maxBytes) {
            throw new ApiException(
                    org.springframework.http.HttpStatus.PAYLOAD_TOO_LARGE,
                    "安装包过大（最大 " + (maxBytes / 1024 / 1024) + " MB）"
            );
        }
        String relativeDir = platform + "/" + versionCode;
        Path targetDir = root.resolve(relativeDir).normalize();
        if (!targetDir.startsWith(root)) {
            throw ApiException.badRequest("非法的版本存储路径");
        }
        Path target = targetDir.resolve(safeName).normalize();
        if (!target.startsWith(targetDir)) {
            throw ApiException.badRequest("非法的安装包文件名");
        }
        Path temp = targetDir.resolve(safeName + ".upload-" + System.nanoTime() + ".tmp");
        try {
            Files.createDirectories(targetDir);
            MessageDigest digest = sha256Digest();
            long total = 0;
            try (InputStream input = file.getInputStream(); OutputStream output = Files.newOutputStream(temp)) {
                byte[] buffer = new byte[64 * 1024];
                int read;
                while ((read = input.read(buffer)) > 0) {
                    total += read;
                    if (total > maxBytes) {
                        throw new ApiException(
                                org.springframework.http.HttpStatus.PAYLOAD_TOO_LARGE,
                                "安装包过大"
                        );
                    }
                    digest.update(buffer, 0, read);
                    output.write(buffer, 0, read);
                }
            }
            if (total <= 0) {
                throw ApiException.badRequest("安装包文件为空");
            }
            try {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
            } catch (IOException ex) {
                Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
            String sha256 = HexFormat.of().formatHex(digest.digest());
            return new StoredRelease(
                    relativeDir + "/" + safeName,
                    safeName,
                    contentTypeFor(extension),
                    total,
                    sha256
            );
        } catch (ApiException ex) {
            deleteQuietly(temp);
            throw ex;
        } catch (IOException ex) {
            deleteQuietly(temp);
            throw new ApiException(org.springframework.http.HttpStatus.INTERNAL_SERVER_ERROR, "保存安装包失败：" + ex.getMessage());
        }
    }

    public Path resolve(String storagePath) {
        Path path = root.resolve(storagePath == null ? "" : storagePath).normalize();
        if (!path.startsWith(root)) {
            throw ApiException.notFound("安装包文件不存在");
        }
        return path;
    }

    public void delete(String storagePath) {
        if (storagePath == null || storagePath.isBlank()) {
            return;
        }
        try {
            Path path = resolve(storagePath);
            Files.deleteIfExists(path);
            Path parent = path.getParent();
            if (parent != null && parent.startsWith(root) && Files.isDirectory(parent)) {
                try (var entries = Files.list(parent)) {
                    if (entries.findAny().isEmpty()) {
                        Files.deleteIfExists(parent);
                    }
                }
            }
        } catch (Exception ignored) {
            // 清理失败不影响主流程
        }
    }

    public long maxBytes() {
        return maxBytes;
    }

    private static boolean isAllowedExtension(String platform, String extension) {
        if ("android".equals(platform)) {
            return ANDROID_EXTENSIONS.contains(extension);
        }
        if ("windows".equals(platform)) {
            return WINDOWS_EXTENSIONS.contains(extension);
        }
        return false;
    }

    private static String sanitizeFileName(String raw) {
        String name = raw.replace("\\", "/");
        int slash = name.lastIndexOf('/');
        if (slash >= 0) {
            name = name.substring(slash + 1);
        }
        name = name.replaceAll("[\\\\/:*?\"<>|\\r\\n]+", "_").trim();
        if (name.isBlank() || name.equals(".") || name.equals("..")) {
            name = "package.bin";
        }
        String extension = extensionOf(name);
        if (name.length() > 120) {
            String base = extension.isEmpty() ? name : name.substring(0, name.length() - extension.length() - 1);
            name = base.substring(0, Math.max(1, 120 - extension.length() - 1)) + (extension.isEmpty() ? "" : "." + extension);
        }
        return name;
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        if (dot < 0 || dot == fileName.length() - 1) {
            return "";
        }
        return fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }

    private static String contentTypeFor(String extension) {
        return switch (extension) {
            case "apk" -> "application/vnd.android.package-archive";
            case "zip" -> "application/zip";
            case "msi", "exe", "7z" -> "application/octet-stream";
            default -> "application/octet-stream";
        };
    }

    private static void deleteQuietly(Path path) {
        try {
            Files.deleteIfExists(path);
        } catch (Exception ignored) {
            // ignore
        }
    }

    private static MessageDigest sha256Digest() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 不可用", ex);
        }
    }

    public record StoredRelease(
            String storagePath,
            String fileName,
            String contentType,
            long sizeBytes,
            String sha256
    ) {
    }
}
