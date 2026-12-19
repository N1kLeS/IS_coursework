package ru.itmo.bet.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.itmo.common.Snapshot;
import static org.junit.jupiter.api.Assertions.*;

public class OddsCalculatorTest {
    private static final Instant START = Instant.parse("2026-01-01T00:00:00Z");

    private Snapshot snapshot(String earned, String overdue, String late, long required, long missing) {
        return new Snapshot("Course", BigDecimal.TEN, true, START, START, START.plusSeconds(100),
            START.plusSeconds(120), START.plusSeconds(200), START.plusSeconds(220), START.plusSeconds(300),
            BigDecimal.TEN, new BigDecimal(earned), new BigDecimal(overdue), new BigDecimal(late), required, missing);
    }

    @Test
    void initialOddsAreTwo() {
        Snapshot s = snapshot("5", "1", "1", 4, 1);
        Map<String, BigDecimal> odds = OddsCalculator.calculate(s, START, s, START);
        assertEquals(5, odds.size());
        odds.values().forEach(value -> assertEquals(new BigDecimal("2.00"), value));
    }

    @Test
    void expiredOutcomesHaveZeroOdds() {
        Snapshot s = snapshot("5", "1", "1", 4, 1);
        Map<String, BigDecimal> odds = OddsCalculator.calculate(s, START, s, START.plusSeconds(110));
        assertEquals(new BigDecimal("0.00"), odds.get("SESSION"));
        assertTrue(odds.get("PPA1").signum() > 0);
        OddsCalculator.calculate(s, START, s, START.plusSeconds(300)).values()
            .forEach(value -> assertEquals(new BigDecimal("0.00"), value));
    }

    @Test
    void changingPerformanceChangesOdds() {
        Snapshot initial = snapshot("0", "0", "0", 0, 0);
        Snapshot current = snapshot("10", "0", "0", 0, 0);
        Map<String, BigDecimal> odds = OddsCalculator.calculate(initial, START, current, START);
        assertTrue(odds.get("SESSION").compareTo(new BigDecimal("2.00")) < 0);
        assertTrue(odds.get("DISMISSAL").compareTo(new BigDecimal("2.00")) > 0);
    }

    @Test
    void missingWorkChangesCurrentStageOdds() {
        Snapshot initial = snapshot("5", "1", "1", 4, 0);
        Snapshot current = snapshot("5", "1", "1", 4, 4);
        Instant now = START.plusSeconds(50);
        assertTrue(OddsCalculator.calculate(initial, START, current, now).get("SESSION")
            .compareTo(OddsCalculator.calculate(initial, START, initial, now).get("SESSION")) > 0);
    }

    @Test
    void zeroPossiblePointsAreSupported() {
        Snapshot s = new Snapshot("Course", BigDecimal.ZERO, true, START, START, START.plusSeconds(100),
            START.plusSeconds(120), START.plusSeconds(200), START.plusSeconds(220), START.plusSeconds(300),
            BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, 0, 0);
        assertEquals(new BigDecimal("2.00"), OddsCalculator.calculate(s, START, s, START).get("SESSION"));
    }
}
