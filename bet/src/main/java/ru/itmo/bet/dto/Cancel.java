package ru.itmo.bet.dto;

import jakarta.validation.constraints.NotBlank;

public record Cancel(
    @NotBlank(message = "Укажите причину отмены.") String reason
) {}
