package com.agentmemory.user_project_service.auth.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Запрос на вход по логину и паролю.
 */
public class LoginRequest {

    @NotBlank(message = "Логин обязателен")
    @Size(max = 64, message = "Логин не должен превышать 64 символа")
    private String login;

    @NotBlank(message = "Пароль обязателен")
    @Size(max = 128, message = "Пароль не должен превышать 128 символов")
    private String password;

    public LoginRequest() {
    }

    public LoginRequest(String login, String password) {
        this.login = login;
        this.password = password;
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
}
