package com.example.service.project.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record AddProjectMemberRequest(
        @NotBlank(message = "请填写成员邮箱")
        @Email(message = "邮箱格式不正确")
        @Size(max = 120, message = "邮箱过长")
        String email,

        @NotBlank(message = "请选择成员角色")
        String role
) {
}
