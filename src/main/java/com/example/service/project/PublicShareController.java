package com.example.service.project;

import com.example.service.common.ApiResponse;
import com.example.service.project.dto.ShareProjectResponse;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/share/{token}")
public class PublicShareController {

    private final ProjectShareService shares;

    public PublicShareController(ProjectShareService shares) {
        this.shares = shares;
    }

    @GetMapping
    public ApiResponse<ShareProjectResponse> info(@PathVariable String token) {
        return ApiResponse.ok(shares.publicInfo(token));
    }

    @GetMapping("/glb")
    public ResponseEntity<Resource> glb(@PathVariable String token) {
        return file(shares.publicGlb(token), true);
    }

    @GetMapping("/schemes/{schemeId}/glb")
    public ResponseEntity<Resource> schemeGlb(@PathVariable String token, @PathVariable String schemeId) {
        return file(shares.publicSchemeGlb(token, schemeId), true);
    }

    @GetMapping("/thumbnail")
    public ResponseEntity<Resource> thumbnail(@PathVariable String token) {
        return file(shares.publicThumbnail(token), false);
    }

    private ResponseEntity<Resource> file(ProjectFile file, boolean attachment) {
        ContentDispositionHelper helper = new ContentDispositionHelper();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .cacheControl(CacheControl.noCache())
                .header(HttpHeaders.CONTENT_DISPOSITION, helper.header(attachment, file.fileName()))
                .body(new FileSystemResource(file.path()));
    }

    private static final class ContentDispositionHelper {
        String header(boolean attachment, String fileName) {
            String safe = fileName == null ? "file" : fileName.replace("\"", "");
            return (attachment ? "attachment" : "inline") + "; filename=\"" + safe + "\"";
        }
    }
}
