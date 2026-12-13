package com.example.service.admin.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record UpdateUserRoleRequest(
        @NotBlank(message = "角色不能为空")
        @Pattern(regexp = "USER|ADMIN", message = "角色只能是 USER 或 ADMIN")
        String role
) {
}
