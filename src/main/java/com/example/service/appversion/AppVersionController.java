package com.example.service.appversion;

import com.example.service.appversion.dto.LatestVersionResponse;
import com.example.service.common.ApiResponse;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/app/version")
public class AppVersionController {

    private final AppVersionService service;

    public AppVersionController(AppVersionService service) {
        this.service = service;
    }

    @GetMapping("/latest")
    public ApiResponse<LatestVersionResponse> latest(
            @RequestParam String platform,
            @RequestParam(defaultValue = "0") int versionCode
    ) {
        return ApiResponse.ok(service.latest(platform, versionCode));
    }

    @GetMapping("/download/{id}")
    public ResponseEntity<Resource> download(@PathVariable long id) {
        AppVersionService.ReleaseFile file = service.download(id);
        ContentDisposition disposition = ContentDisposition.attachment()
                .filename(file.fileName(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .contentLength(file.sizeBytes())
                .cacheControl(CacheControl.noStore())
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .header("X-Release-Version-Code", Integer.toString(file.versionCode()))
                .header("X-Release-Version-Name", URLEncoder.encode(file.versionName(), StandardCharsets.UTF_8))
                .header("X-Release-File-Name", URLEncoder.encode(file.fileName(), StandardCharsets.UTF_8))
                .header("X-Release-Sha256", file.sha256())
                .header("X-Release-Size-Bytes", Long.toString(file.sizeBytes()))
                .body(new FileSystemResource(file.path()));
    }
}
