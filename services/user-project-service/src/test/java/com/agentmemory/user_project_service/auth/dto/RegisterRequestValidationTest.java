package com.agentmemory.user_project_service.auth.dto;

import com.agentmemory.user_project_service.entity.enums.RoleName;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class RegisterRequestValidationTest {

    private static final Validator VALIDATOR = Validation.buildDefaultValidatorFactory().getValidator();

    @Test
    void acceptsValidRequest() {
        assertThat(VALIDATOR.validate(validRequest())).isEmpty();
    }

    @Test
    void acceptsRequestWithoutOptionalFields() {
        RegisterRequest request = new RegisterRequest("john.doe", "Str0ng!Passw0rd", RoleName.DEVELOPER, null, null);

        assertThat(VALIDATOR.validate(request)).isEmpty();
    }

    @Test
    void rejectsMissingLogin() {
        RegisterRequest request = validRequest();
        request.setLogin(null);

        assertViolation(request, "login");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "john doe", "джон", "john@doe", "john_doe!",
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void rejectsInvalidLogin(String login) {
        RegisterRequest request = validRequest();
        request.setLogin(login);

        assertViolation(request, "login");
    }

    @ParameterizedTest
    @ValueSource(strings = {"short1!A", "str0ng!passw0rd", "Strong!Password", "StrongPassw0rd", "Str0ng Passw0rd",
            "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
                    + "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"})
    void rejectsWeakPassword(String password) {
        RegisterRequest request = validRequest();
        request.setPassword(password);

        assertViolation(request, "password");
    }

    @Test
    void rejectsMissingRole() {
        RegisterRequest request = validRequest();
        request.setRole(null);

        assertViolation(request, "role");
    }

    @Test
    void rejectsInvalidEmail() {
        RegisterRequest request = validRequest();
        request.setEmail("not-an-email");

        assertViolation(request, "email");
    }

    @Test
    void rejectsTooLongFullName() {
        RegisterRequest request = validRequest();
        request.setFullName("и".repeat(256));

        assertViolation(request, "fullName");
    }

    private static RegisterRequest validRequest() {
        return new RegisterRequest("john.doe", "Str0ng!Passw0rd", RoleName.DEVELOPER, "Иван Петров",
                "john.doe@example.com");
    }

    private static void assertViolation(RegisterRequest request, String property) {
        Set<ConstraintViolation<RegisterRequest>> violations = VALIDATOR.validate(request);

        assertThat(violations).extracting(violation -> violation.getPropertyPath().toString()).contains(property);
    }
}
