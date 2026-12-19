package ru.itmo.generator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import ru.itmo.common.Fact;
import ru.itmo.common.GenerationCandidate;

final class FactGenerator {
    static Fact next(GenerationCandidate candidate) {
        int student = candidate.studentId();
        int course = candidate.courseId();
        if (candidate.uncreditedCount() == 0 && candidate.earned().compareTo(candidate.passPoints()) >= 0) {
            return new Fact(UUID.randomUUID(), student, course, "PASS", Instant.now(),
                null, null, null, null, null, false);
        }
        if (candidate.checkpointId() == null) {
            throw new IllegalStateException("Нет доступных контрольных точек для начисления баллов.");
        }
        BigDecimal maximum = candidate.maxPoints();
        int percent = ThreadLocalRandom.current().nextInt(25, 61);
        BigDecimal increment = maximum.multiply(BigDecimal.valueOf(percent, 2)).setScale(2, RoundingMode.UP);
        BigDecimal total = candidate.points().add(increment).min(maximum);
        return new Fact(UUID.randomUUID(), student, course, "POINT", Instant.now(),
            candidate.checkpointId(), total, candidate.credited() || total.compareTo(maximum) == 0, null, null, false);
    }
}
