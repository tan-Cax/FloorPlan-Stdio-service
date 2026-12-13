package com.example.service.common;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ApiResponseTest {

    @Test
    void okWrapsDataWithDefaultMessage() {
        ApiResponse<String> response = ApiResponse.ok("payload");

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("ok");
        assertThat(response.data()).isEqualTo("payload");
    }

    @Test
    void okWithCustomMessageKeepsBothMessageAndData() {
        ApiResponse<Integer> response = ApiResponse.ok("已保存", 42);

        assertThat(response.success()).isTrue();
        assertThat(response.message()).isEqualTo("已保存");
        assertThat(response.data()).isEqualTo(42);
    }

    @Test
    void errorHasNoData() {
        ApiResponse<Object> response = ApiResponse.error("出错了");

        assertThat(response.success()).isFalse();
        assertThat(response.message()).isEqualTo("出错了");
        assertThat(response.data()).isNull();
    }
}
