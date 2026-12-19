package ru.itmo.bet.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;
import java.util.UUID;

public record Stake(
    @Positive(message = "Укажите номер прогноза.") int eventId,
    @NotBlank(message = "Укажите исход.") String code,
    @NotNull(message = "Укажите сумму ставки.")
    @Positive(message = "Укажите положительную сумму ставки.") BigDecimal amount,
    @NotNull(message = "Укажите идентификатор запроса.") UUID requestId
) {}
