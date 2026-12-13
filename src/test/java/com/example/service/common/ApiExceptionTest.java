package com.example.service.common;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import static org.assertj.core.api.Assertions.assertThat;

class ApiExceptionTest {

    @Test
    void badRequestUsesBadRequestStatus() {
        ApiException exception = ApiException.badRequest("参数错误");

        assertThat(exception.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(exception.getMessage()).isEqualTo("参数错误");
    }

    @Test
    void unauthorizedUsesUnauthorizedStatus() {
        ApiException exception = ApiException.unauthorized("未登录");

        assertThat(exception.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED);
        assertThat(exception.getMessage()).isEqualTo("未登录");
    }

    @Test
    void forbiddenUsesForbiddenStatus() {
        ApiException exception = ApiException.forbidden("无权访问");

        assertThat(exception.getStatus()).isEqualTo(HttpStatus.FORBIDDEN);
        assertThat(exception.getMessage()).isEqualTo("无权访问");
    }

    @Test
    void notFoundUsesNotFoundStatus() {
        ApiException exception = ApiException.notFound("不存在");

        assertThat(exception.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
        assertThat(exception.getMessage()).isEqualTo("不存在");
    }

    @Test
    void conflictUsesConflictStatus() {
        ApiException exception = ApiException.conflict("邮箱已注册");

        assertThat(exception.getStatus()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(exception.getMessage()).isEqualTo("邮箱已注册");
    }

    @Test
    void explicitStatusIsPreserved() {
        ApiException exception = new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "崩溃");

        assertThat(exception.getStatus()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(exception.getMessage()).isEqualTo("崩溃");
    }
}
