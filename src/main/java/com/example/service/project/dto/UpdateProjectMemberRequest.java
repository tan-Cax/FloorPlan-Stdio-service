package com.example.service.project.dto;

import jakarta.validation.constraints.NotBlank;

public record UpdateProjectMemberRequest(
        @NotBlank(message = "请选择成员角色")
        String role
) {
}
