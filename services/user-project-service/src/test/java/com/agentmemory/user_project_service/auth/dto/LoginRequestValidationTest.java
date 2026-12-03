package com.agentmemory.user_project_service.auth.dto;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class LoginRequestValidationTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsValidRequest() {
        assertThat(VALIDATOR.validate(new LoginRequest("john.doe", "Str0ng!Passw0rd"))).isEmpty();
    }

    @Test
    void rejectsBlankLogin() {
        assertViolation(new LoginRequest("   ", "Str0ng!Passw0rd"), "login");
    }

    @Test
    void rejectsTooLongLogin() {
        assertViolation(new LoginRequest("a".repeat(65), "Str0ng!Passw0rd"), "login");
    }

    @Test
    void rejectsBlankPassword() {
        assertViolation(new LoginRequest("john.doe", ""), "password");
    }

    private static void assertViolation(LoginRequest request, String property) {
        Set<ConstraintViolation<LoginRequest>> violations = VALIDATOR.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString()).contains(property);
    }
}
