package com.example.service.web;

import com.example.service.admin.dto.UpdateUserRoleRequest;
import com.example.service.admin.dto.UpdateUserStatusRequest;
import com.example.service.auth.dto.LoginRequest;
import com.example.service.auth.dto.RegisterRequest;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RequestValidationTest {

    private Validator validator;

    @BeforeEach
    void setUp() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    @Test
    void registerAcceptsValidRequest() {
        RegisterRequest request = new RegisterRequest(
                "alice@example.com", "password123", "Alice"
        );

        assertThat(validator.validate(request)).isEmpty();
    }

    @Test
    void registerRejectsMalformedEmail() {
        RegisterRequest request = new RegisterRequest(
                "not-an-email", "password123", "Alice"
        );

        assertThat(propertyNames(request)).contains("email");
    }

    @Test
    void registerRejectsShortAndLongPasswords() {
        assertThat(propertyNames(new RegisterRequest(
                "alice@example.com", "short", "Alice"
        ))).contains("password");

        assertThat(propertyNames(new RegisterRequest(
                "alice@example.com", "a".repeat(65), "Alice"
        ))).contains("password");
    }

    @Test
    void registerRejectsBlankNickname() {
        RegisterRequest request = new RegisterRequest(
                "alice@example.com", "password123", "   "
        );

        assertThat(propertyNames(request)).contains("nickname");
    }

    @Test
    void loginRejectsBlankFields() {
        assertThat(propertyNames(new LoginRequest("", "password123"))).contains("email");
        assertThat(propertyNames(new LoginRequest("alice@example.com", " "))).contains("password");
    }

    @Test
    void updateUserRoleAcceptsOnlyUserAndAdmin() {
        assertThat(validator.validate(new UpdateUserRoleRequest("USER"))).isEmpty();
        assertThat(validator.validate(new UpdateUserRoleRequest("ADMIN"))).isEmpty();
        assertThat(propertyNames(new UpdateUserRoleRequest("SUPER"))).contains("role");
        assertThat(propertyNames(new UpdateUserRoleRequest(" "))).contains("role");
    }

    @Test
    void updateUserStatusAcceptsOnlyZeroAndOne() {
        assertThat(validator.validate(new UpdateUserStatusRequest(0))).isEmpty();
        assertThat(validator.validate(new UpdateUserStatusRequest(1))).isEmpty();
        assertThat(propertyNames(new UpdateUserStatusRequest(-1))).contains("status");
        assertThat(propertyNames(new UpdateUserStatusRequest(2))).contains("status");
        assertThat(propertyNames(new UpdateUserStatusRequest(null))).contains("status");
    }

    private <T> Set<String> propertyNames(T request) {
        return validator.validate(request)
                .stream()
                .map(ConstraintViolation::getPropertyPath)
                .map(Object::toString)
                .collect(java.util.stream.Collectors.toSet());
    }
}
