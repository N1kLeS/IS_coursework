package ru.itmo.student.dto;

import java.math.BigDecimal;
import java.time.Instant;

public record Checkpoint(String code, String title, String pointType, BigDecimal maxPoints, Instant dueAt,
                         Boolean mandatory) {}
