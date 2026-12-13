package com.example.service.web;

import com.example.service.common.ApiException;
import com.example.service.common.ApiResponse;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.mock.http.MockHttpInputMessage;
import org.springframework.validation.BeanPropertyBindingResult;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;

import java.lang.reflect.Method;

import static org.assertj.core.api.Assertions.assertThat;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void mapsApiExceptionToItsStatusAndMessage() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleApi(ApiException.conflict("邮箱已注册"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(response.getBody().success()).isFalse();
        assertThat(response.getBody().message()).isEqualTo("邮箱已注册");
        assertThat(response.getBody().data()).isNull();
    }

    @Test
    void mapsValidationErrorToFirstFieldMessage() throws Exception {
        Method method = GlobalExceptionHandlerTest.class
                .getDeclaredMethod("validationTarget", String.class);
        BeanPropertyBindingResult binding = new BeanPropertyBindingResult(new Object(), "request");
        binding.addError(new FieldError("request", "email", "邮箱格式不正确"));

        MethodArgumentNotValidException exception = new MethodArgumentNotValidException(
                new MethodParameter(method, 0),
                binding
        );

        ResponseEntity<ApiResponse<Void>> response = handler.handleValidation(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).isEqualTo("邮箱格式不正确");
    }

    @Test
    void mapsUnreadableBodyToBadRequest() {
        HttpMessageNotReadableException exception = new HttpMessageNotReadableException(
                "bad json",
                new MockHttpInputMessage(new byte[0])
        );

        ResponseEntity<ApiResponse<Void>> response = handler.handleUnreadable(exception);

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST);
        assertThat(response.getBody().message()).isEqualTo("请求体格式不正确");
    }

    @Test
    void mapsUnexpectedExceptionToInternalServerError() {
        ResponseEntity<ApiResponse<Void>> response =
                handler.handleOther(new IllegalStateException("boom"));

        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.INTERNAL_SERVER_ERROR);
        assertThat(response.getBody().message()).isEqualTo("服务器内部错误");
    }

    private static void validationTarget(String email) {
        // 仅用于构造 MethodParameter。
    }
}
