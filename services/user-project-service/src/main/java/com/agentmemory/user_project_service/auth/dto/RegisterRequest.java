package com.agentmemory.user_project_service.auth.dto;

import com.agentmemory.user_project_service.entity.enums.RoleName;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Запрос на регистрацию нового пользователя.
 */
public class RegisterRequest {

    private static final String LOGIN_PATTERN = "^[A-Za-z0-9._-]{3,64}$";

    private static final String PASSWORD_PATTERN = "^(?=.*[a-z])(?=.*[A-Z])(?=.*\\d)(?=.*[^A-Za-z0-9\\s]).{12,128}$";

    private static final String LOGIN_MESSAGE = "Логин должен содержать от 3 до 64 символов: "
            + "латинские буквы, цифры, точку, подчёркивание или дефис";

    private static final String PASSWORD_MESSAGE = "Пароль должен содержать от 12 до 128 символов, "
            + "строчную и заглавную буквы, цифру и специальный символ";

    @NotBlank(message = "Логин обязателен")
    @Pattern(regexp = LOGIN_PATTERN, message = LOGIN_MESSAGE)
    private String login;

    @NotBlank(message = "Пароль обязателен")
    @Pattern(regexp = PASSWORD_PATTERN, message = PASSWORD_MESSAGE)
    private String password;

    @NotNull(message = "Роль обязательна")
    private RoleName role;

    @Size(max = 255, message = "Полное имя не должно превышать 255 символов")
    private String fullName;

    @Email(message = "Некорректный адрес электронной почты")
    @Size(max = 255, message = "Адрес электронной почты не должен превышать 255 символов")
    private String email;

    public RegisterRequest() {
    }

    public RegisterRequest(String login, String password, RoleName role, String fullName, String email) {
        this.login = login;
        this.password = password;
        this.role = role;
        this.fullName = fullName;
        this.email = email;
    }

    public String getLogin() {
        return login;
    }

    public void setLogin(String login) {
        this.login = login;
    }

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public RoleName getRole() {
        return role;
    }

    public void setRole(RoleName role) {
        this.role = role;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }
}
