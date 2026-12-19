package ru.itmo.bet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record Registration(
    @NotBlank(message = "Укажите логин.") String login,
    @NotBlank(message = "Укажите пароль.")
    @Size(min = 8, message = "Пароль должен содержать не менее 8 символов.") String password,
    @Positive(message = "Укажите номер студента.") int studentId
) {}
