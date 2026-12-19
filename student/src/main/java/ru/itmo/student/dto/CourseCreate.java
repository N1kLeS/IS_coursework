package ru.itmo.student.dto;

import java.math.BigDecimal;
import java.util.List;

public record CourseCreate(Integer termId, String title, BigDecimal passPoints, List<Integer> groupIds,
                           List<Checkpoint> checkpoints) {}
