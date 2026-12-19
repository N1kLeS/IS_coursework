package ru.itmo.bet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.Instant;

public record Publish(
    @Positive(message = "Укажите номер студента.") int studentId,
    @Positive(message = "Укажите номер дисциплины.") int courseId,
    @NotBlank(message = "Укажите описание прогноза.") String description,
    @NotNull(message = "Укажите дату открытия приёма ставок.") Instant opensAt,
    @NotNull(message = "Укажите дату закрытия приёма ставок.") Instant closesAt
) {}
