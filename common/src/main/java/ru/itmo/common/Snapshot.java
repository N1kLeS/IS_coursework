package ru.itmo.common;

import java.math.BigDecimal;
import java.time.Instant;

public record Snapshot(String title, BigDecimal passPoints, boolean publishable,
                       Instant startsAt, Instant sessionStartsAt, Instant sessionEndsAt,
                       Instant ppa1StartsAt, Instant ppa1EndsAt, Instant ppa2StartsAt, Instant ppa2EndsAt,
                       BigDecimal possible, BigDecimal earned, BigDecimal overdue, BigDecimal late,
                       long requiredCount, long uncreditedCount) {}
