package com.example.service.project;

import com.example.service.common.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;

@Component
public class ProjectAssetStorage {

    private static final Logger log = LoggerFactory.getLogger(ProjectAssetStorage.class);
    private static final int THUMBNAIL_MAX_WIDTH = 480;
    private static final long MAX_FINAL_GLB_BYTES = 200L * 1024 * 1024;

    private final Path root;

    public ProjectAssetStorage(@Value("${app.storage.projects-root:./data/projects}") String root) {
        this.root = Paths.get(root).toAbsolutePath().normalize();
        try {
            Files.createDirectories(this.root);
        } catch (IOException ex) {
            throw new IllegalStateException("无法创建服务器项目存储目录: " + this.root, ex);
        }
    }

    public StoredPlan savePlan(String projectId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("请上传户型图");
        }

        String originalName = file.getOriginalFilename() == null ? "plan" : file.getOriginalFilename();
        String contentType = normalizeContentType(file.getContentType(), originalName);
        if (contentType == null) {
            throw ApiException.badRequest("户型图仅支持 JPG、PNG");
        }

        try {
            byte[] bytes = file.getBytes();
            BufferedImage image;
            try (ByteArrayInputStream in = new ByteArrayInputStream(bytes)) {
                image = ImageIO.read(in);
            }
            if (image == null || image.getWidth() < 50 || image.getHeight() < 50) {
                throw ApiException.badRequest("户型图无法解析或尺寸过小");
            }

            String extension = "image/png".equals(contentType) ? "png" : "jpg";
            String fileName = "plan." + extension;
            Path dir = projectDir(projectId);
            Files.createDirectories(dir);
            Files.write(
                    dir.resolve(fileName),
                    bytes,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            );

            String thumbnailFile = "thumbnail.png";
            writeThumbnail(image, dir.resolve(thumbnailFile));

            log.info("[ProjectAsset] savePlan projectId={} file={} size={}x{}",
                    projectId, fileName, image.getWidth(), image.getHeight());
            return new StoredPlan(
                    fileName,
                    contentType,
                    image.getWidth(),
                    image.getHeight(),
                    thumbnailFile
            );
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalStateException("保存服务器户型图失败", ex);
        }
    }

    public void saveThumbnail(String projectId, MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return;
        }
        try {
            byte[] bytes = file.getBytes();
            Path dir = projectDir(projectId);
            Files.createDirectories(dir);
            Files.write(
                    dir.resolve("thumbnail.png"),
                    bytes,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            );
            log.info("[ProjectAsset] saveThumbnail projectId={} bytes={}", projectId, bytes.length);
        } catch (IOException ex) {
            throw new IllegalStateException("保存服务器缩略图失败", ex);
        }
    }

    public StoredRender saveFinalGlb(String projectId, MultipartFile file) {
        byte[] bytes = validateGlb(file);
        try {
            String fileName = "final.glb";
            Path dir = projectDir(projectId);
            Files.createDirectories(dir);
            Files.write(
                    dir.resolve(fileName),
                    bytes,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            );
            String sha256 = sha256(bytes);
            log.info("[ProjectAsset] saveFinalGlb projectId={} bytes={} sha256={}",
                    projectId, bytes.length, sha256);
            return new StoredRender(fileName, sha256, bytes.length);
        } catch (IOException ex) {
            throw new IllegalStateException("保存最终效果模型失败", ex);
        }
    }

    private byte[] validateGlb(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("GLB 文件为空");
        }
        try {
            byte[] bytes = file.getBytes();
            if (bytes.length < 12 || bytes.length > MAX_FINAL_GLB_BYTES) {
                throw ApiException.badRequest("最终效果模型文件大小无效");
            }
            if (bytes[0] != 'g' || bytes[1] != 'l' || bytes[2] != 'T' || bytes[3] != 'F') {
                throw ApiException.badRequest("最终效果文件不是有效的 GLB");
            }
            int version = (bytes[4] & 0xff)
                    | ((bytes[5] & 0xff) << 8)
                    | ((bytes[6] & 0xff) << 16)
                    | ((bytes[7] & 0xff) << 24);
            if (version != 2) {
                throw ApiException.badRequest("仅支持 glTF 2.0 GLB");
            }
            return bytes;
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalStateException("读取最终效果模型失败", ex);
        }
    }

    private static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }

    public Path resolve(String projectId, String fileName) {
        if (fileName == null || fileName.isBlank()) {
            throw ApiException.notFound("文件不存在");
        }
        Path dir = projectDir(projectId);
        Path path = dir.resolve(fileName).normalize();
        if (!path.startsWith(dir)) {
            throw ApiException.badRequest("非法文件路径");
        }
        if (!Files.exists(path)) {
            throw ApiException.notFound("文件不存在");
        }
        return path;
    }

    public void deleteProject(String projectId) {
        // 保留方法供扩展使用：当前由数据库级联与按方案文件覆盖
        try {
            Path dir = projectDir(projectId);
            if (Files.exists(dir)) {
                Files.walk(dir).sorted(java.util.Comparator.reverseOrder()).forEach(path -> {
                    try {
                        Files.deleteIfExists(path);
                    } catch (IOException e) {
                        log.warn("Failed to delete {}", path, e);
                    }
                });
            }
        } catch (IOException ex) {
            log.warn("Failed to delete project directory {}", projectId, ex);
        }
    }

    private Path projectDir(String projectId) {
        return root.resolve(projectId).normalize();
    }

    private Path schemeDir(String projectId, String schemeKey) {
        if (schemeKey == null || !schemeKey.matches("[A-Za-z0-9_-]{1,64}")) {
            throw ApiException.badRequest("非法的方案标识");
        }
        Path project = projectDir(projectId);
        Path schemesRoot = project.resolve("schemes").normalize();
        Path dir = schemesRoot.resolve(schemeKey).normalize();
        if (!dir.startsWith(schemesRoot)) {
            throw ApiException.badRequest("非法的方案路径");
        }
        return dir;
    }

    public StoredRender saveFinalGlb(String projectId, String schemeKey, MultipartFile file) {
        byte[] bytes = validateGlb(file);
        try {
            Path dir = schemeDir(projectId, schemeKey);
            Files.createDirectories(dir);
            Files.write(
                    dir.resolve("final.glb"),
                    bytes,
                    StandardOpenOption.CREATE,
                    StandardOpenOption.TRUNCATE_EXISTING
            );
            String relative = "schemes/" + schemeKey + "/final.glb";
            String sha256 = sha256(bytes);
            log.info("[ProjectAsset] saveSchemeFinalGlb projectId={} schemeId={} bytes={} sha256={}",
                    projectId, schemeKey, bytes.length, sha256);
            return new StoredRender(relative, sha256, bytes.length);
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalStateException("保存最终效果模型失败", ex);
        }
    }

    private String normalizeContentType(String contentType, String originalName) {
        if (contentType != null) {
            String lower = contentType.toLowerCase(Locale.ROOT);
            if (lower.contains("png")) {
                return "image/png";
            }
            if (lower.contains("jpeg") || lower.contains("jpg")) {
                return "image/jpeg";
            }
        }
        String name = originalName.toLowerCase(Locale.ROOT);
        if (name.endsWith(".png")) {
            return "image/png";
        }
        if (name.endsWith(".jpg") || name.endsWith(".jpeg")) {
            return "image/jpeg";
        }
        return null;
    }

    private void writeThumbnail(BufferedImage source, Path target) throws IOException {
        double scale = Math.min(1.0, (double) THUMBNAIL_MAX_WIDTH / source.getWidth());
        int width = Math.max(1, (int) Math.round(source.getWidth() * scale));
        int height = Math.max(1, (int) Math.round(source.getHeight() * scale));

        BufferedImage thumbnail = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        Graphics2D graphics = thumbnail.createGraphics();
        try {
            graphics.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR
            );
            graphics.setColor(Color.WHITE);
            graphics.fillRect(0, 0, width, height);
            graphics.drawImage(source, 0, 0, width, height, null);
        } finally {
            graphics.dispose();
        }
        ImageIO.write(thumbnail, "png", target.toFile());
    }

    public record StoredPlan(
            String fileName,
            String contentType,
            int width,
            int height,
            String thumbnailFile
    ) {
    }

    public record StoredRender(
            String fileName,
            String sha256,
            int bytes
    ) {
    }
}
