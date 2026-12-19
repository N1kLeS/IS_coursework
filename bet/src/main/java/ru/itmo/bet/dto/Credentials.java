package ru.itmo.bet.dto;

import jakarta.validation.constraints.NotBlank;

public record Credentials(
    @NotBlank(message = "Укажите логин.") String login,
    @NotBlank(message = "Укажите пароль.") String password
) {}
