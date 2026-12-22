package com.example.service.appversion;

import com.example.service.appversion.dto.AppVersionResponse;
import com.example.service.common.ApiResponse;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequestMapping("/api/admin/app-versions")
public class AdminAppVersionController {

    private final AppVersionService service;

    public AdminAppVersionController(AppVersionService service) {
        this.service = service;
    }

    @GetMapping
    public ApiResponse<List<AppVersionResponse>> list(
            @RequestParam(required = false) String platform
    ) {
        return ApiResponse.ok(service.list(platform));
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ApiResponse<AppVersionResponse> upload(
            @RequestParam String platform,
            @RequestParam int versionCode,
            @RequestParam String versionName,
            @RequestParam(required = false) String releaseNotes,
            @RequestParam(defaultValue = "false") boolean forceUpdate,
            @RequestParam(defaultValue = "0") int minSupportedVersion,
            @RequestPart("file") MultipartFile file
    ) {
        return ApiResponse.ok("版本已上传（草稿）", service.upload(
                platform,
                versionCode,
                versionName,
                releaseNotes,
                forceUpdate,
                minSupportedVersion,
                file
        ));
    }

    @PatchMapping("/{id}/publish")
    public ApiResponse<AppVersionResponse> publish(@PathVariable long id) {
        return ApiResponse.ok("版本已发布", service.publish(id));
    }

    @PatchMapping("/{id}/offline")
    public ApiResponse<AppVersionResponse> offline(@PathVariable long id) {
        return ApiResponse.ok("版本已下线", service.offline(id));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ApiResponse.ok("版本已删除", null);
    }
}
