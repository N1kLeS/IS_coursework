package ru.itmo.common;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record Fact(UUID id, int studentId, Integer courseId, String kind, Instant occurredAt,
                   Integer checkpointId, BigDecimal points, Boolean credited, String newStatus,
                   String reason, boolean invalidates) {}
