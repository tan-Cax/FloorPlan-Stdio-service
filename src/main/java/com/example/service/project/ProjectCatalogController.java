package com.example.service.project;

import com.example.service.auth.AuthUseCase;
import com.example.service.auth.dto.UserResponse;
import com.example.service.common.ApiResponse;
import com.example.service.web.CookieService;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/projects")
public class ProjectCatalogController {

    private static final Logger log = LoggerFactory.getLogger(ProjectCatalogController.class);

    private final ProjectCatalogUseCase projects;
    private final AuthUseCase auth;
    private final CookieService cookies;

    public ProjectCatalogController(
            ProjectCatalogUseCase projects,
            AuthUseCase auth,
            CookieService cookies
    ) {
        this.projects = projects;
        this.auth = auth;
        this.cookies = cookies;
    }

    @GetMapping
    public ApiResponse<List<RemoteProjectResponse>> list(HttpServletRequest request) {
        UserResponse user = currentUser(request);
        return ApiResponse.ok(projects.list(user.id()));
    }

    @GetMapping("/{id}")
    public ApiResponse<RemoteProjectResponse> detail(
            @PathVariable String id,
            HttpServletRequest request
    ) {
        UserResponse user = currentUser(request);
        return ApiResponse.ok(projects.detail(user.id(), id));
    }

    @GetMapping("/{id}/plan")
    public ResponseEntity<Resource> plan(@PathVariable String id, HttpServletRequest request) {
        UserResponse user = currentUser(request);
        return file(projects.planFile(user.id(), id));
    }

    @GetMapping("/{id}/thumbnail")
    public ResponseEntity<Resource> thumbnail(@PathVariable String id, HttpServletRequest request) {
        UserResponse user = currentUser(request);
        return file(projects.thumbnailFile(user.id(), id));
    }

    @GetMapping("/{id}/final")
    public ResponseEntity<Resource> finalModel(@PathVariable String id, HttpServletRequest request) {
        UserResponse user = currentUser(request);
        return file(projects.finalFile(user.id(), id));
    }

    @PostMapping(value = "/sync", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<RemoteProjectResponse> sync(
            @RequestParam String clientProjectId,
            @RequestParam String name,
            @RequestParam(defaultValue = "0") int revision,
            @RequestParam(required = false) Integer planWidth,
            @RequestParam(required = false) Integer planHeight,
            @RequestPart("plan") MultipartFile plan,
            @RequestPart(value = "thumbnail", required = false) MultipartFile thumbnail,
            @RequestPart(value = "finalGlb", required = false) MultipartFile finalGlb,
            @RequestParam(required = false) String renderHash,
            @RequestParam(required = false) Long renderUpdatedAt,
            @RequestParam(required = false) String roomSummaryJson,
            @RequestParam(required = false) String schemeId,
            @RequestParam(required = false) String schemeName,
            @RequestParam(required = false) String schemeDescription,
            HttpServletRequest request
    ) {
        UserResponse user = currentUser(request);
        ProjectSyncCommand command = new ProjectSyncCommand(
                clientProjectId,
                name,
                revision,
                planWidth,
                planHeight,
                plan,
                thumbnail,
                finalGlb,
                renderHash,
                renderUpdatedAt,
                roomSummaryJson,
                schemeId,
                schemeName,
                schemeDescription
        );
        log.info("[ProjectCatalog] sync-request userId={} clientProjectId={} name={} schemeId={} hasFinalGlb={}",
                user.id(), clientProjectId, name, schemeId, finalGlb != null && !finalGlb.isEmpty());
        return ApiResponse.ok("项目已发布", projects.sync(user.id(), command));
    }

    @GetMapping("/{id}/schemes")
    public ApiResponse<List<com.example.service.project.dto.ProjectSchemeResponse>> schemes(
            @PathVariable String id,
            HttpServletRequest request
    ) {
        UserResponse user = currentUser(request);
        return ApiResponse.ok(projects.listSchemes(user.id(), id));
    }

    @GetMapping("/{id}/schemes/{schemeId}/final")
    public ResponseEntity<Resource> schemeFinal(
            @PathVariable String id,
            @PathVariable String schemeId,
            HttpServletRequest request
    ) {
        UserResponse user = currentUser(request);
        return file(projects.schemeFinalFile(user.id(), id, schemeId));
    }

    /**
     * 兼容旧调用方/测试：不携带方案、最终效果模型时仅同步项目元数据与图片。
     */
    public ApiResponse<RemoteProjectResponse> sync(
            String clientProjectId,
            String name,
            int revision,
            Integer planWidth,
            Integer planHeight,
            MultipartFile plan,
            MultipartFile thumbnail,
            HttpServletRequest request
    ) {
        return sync(clientProjectId, name, revision, planWidth, planHeight, plan, thumbnail,
                null, null, null, null, null, null, null, request);
    }

    private UserResponse currentUser(HttpServletRequest request) {
        return auth.me(cookies.readToken(request));
    }

    private ResponseEntity<Resource> file(ProjectFile file) {
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .cacheControl(CacheControl.noCache())
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"" + file.fileName() + "\""
                )
                .body(new FileSystemResource(file.path()));
    }
}
