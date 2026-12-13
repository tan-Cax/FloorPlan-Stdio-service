package com.example.service.web;

import com.example.service.common.ApiResponse;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ApiInfoControllerTest {

    private final ApiInfoController controller = new ApiInfoController();

    @Test
    void indexReportsServiceMetadata() {
        ApiResponse<Map<String, Object>> response = controller.index();

        assertThat(response.success()).isTrue();
        assertThat(response.data())
                .containsEntry("service", "floorplan-service")
                .containsEntry("version", "0.0.1")
                .containsEntry("authBase", "/api/auth")
                .containsEntry("admin", "/admin/");
    }

    @Test
    void healthReportsUp() {
        ApiResponse<Map<String, String>> response = controller.health();

        assertThat(response.success()).isTrue();
        assertThat(response.data()).containsEntry("status", "UP");
    }
}
