package ru.itmo.bet.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import ru.itmo.common.Snapshot;

public final class OddsCalculator {
    private static final String[] OUTCOMES = {"SESSION", "PPA1", "PPA2", "RESTRUCTURING", "DISMISSAL"};
    private static final double[][] C = {
        {-1.5, .5, 1, 1, .5},
        {0, -1.5, .5, 1, 1},
        {0, 0, -1.5, 1, 1}
    };

    private OddsCalculator() {}

    public static Map<String, BigDecimal> calculate(Snapshot initial, Instant createdAt, Snapshot current, Instant now) {
        double[] initialProbabilities = probabilities(initial, createdAt);
        double[] currentProbabilities = probabilities(current, now);
        Map<String, BigDecimal> odds = new LinkedHashMap<>();
        for (int i = 0; i < OUTCOMES.length; i++) {
            double p = currentProbabilities[i];
            double k = p == 0 ? 0 : Math.min(20, 1 + initialProbabilities[i] / p);
            odds.put(OUTCOMES[i], BigDecimal.valueOf(k).setScale(2, RoundingMode.HALF_UP));
        }
        return odds;
    }

    private static double[] probabilities(Snapshot s, Instant now) {
        Instant[] starts = {s.startsAt(), s.ppa1StartsAt(), s.ppa2StartsAt()};
        Instant[] ends = {s.sessionEndsAt(), s.ppa1EndsAt(), s.ppa2EndsAt()};
        int stage = 0;
        while (stage < 3 && !now.isBefore(ends[stage])) stage++;
        double[] p = new double[5];
        if (stage == 3) return p;
        double possible = s.possible().doubleValue();
        double g = possible == 0 ? 0 : s.earned().doubleValue() / possible;
        double d = possible == 0 ? 0 : s.overdue().doubleValue() / possible;
        double l = possible == 0 ? 0 : s.late().doubleValue() / possible;
        double m = s.requiredCount() == 0 ? 0 : (double) s.uncreditedCount() / s.requiredCount();
        double[] base = {
            2*g - 2.5*d - .5*l,
            .5*g + d + .5*l,
            -.3*g + 1.5*d + .8*l,
            -.6*g + 1.2*d + .8*l,
            -1.2*g + .8*d + .3*l
        };
        double length = seconds(Duration.between(starts[stage], ends[stage]));
        double elapsed = seconds(Duration.between(starts[stage], now));
        double u = length <= 0 ? 1 : Math.max(0, Math.min(1, elapsed / length));
        double max = Double.NEGATIVE_INFINITY;
        for (int i = stage; i < 5; i++) {
            p[i] = .5 * base[i] + C[stage][i] * u - (i == stage ? 2 * m * u : 0);
            max = Math.max(max, p[i]);
        }
        double sum = 0;
        for (int i = stage; i < 5; i++) {
            p[i] = Math.exp(p[i] - max);
            sum += p[i];
        }
        for (int i = stage; i < 5; i++) p[i] /= sum;
        return p;
    }

    private static double seconds(Duration duration) {
        return duration.getSeconds() + duration.getNano() / 1_000_000_000.0;
    }
}
