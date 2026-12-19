package ru.itmo.common;

import java.math.BigDecimal;

public record GenerationCandidate(int studentId, int courseId, BigDecimal passPoints,
                                  BigDecimal earned, long uncreditedCount, Integer checkpointId,
                                  BigDecimal maxPoints, BigDecimal points, boolean credited) {}
