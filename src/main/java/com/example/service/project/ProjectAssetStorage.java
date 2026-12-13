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
import java.util.Locale;

@Component
public class ProjectAssetStorage {

    private static final Logger log = LoggerFactory.getLogger(ProjectAssetStorage.class);
    private static final int THUMBNAIL_MAX_WIDTH = 480;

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

    private Path projectDir(String projectId) {
        return root.resolve(projectId).normalize();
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
}
