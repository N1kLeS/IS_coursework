package ru.itmo.bet.dto;

import java.time.Instant;
import ru.itmo.common.Snapshot;

public record Event(int id, int student, int course, Instant createdAt, Instant startsAt, Instant sessionEnd,
                    Instant ppa1Start, Instant ppa1End, Instant ppa2Start, Instant ppa2End) {
    public Snapshot withCalendar(Snapshot s) {
        return new Snapshot(s.title(), s.passPoints(), s.publishable(), startsAt, s.sessionStartsAt(),
            sessionEnd, ppa1Start, ppa1End, ppa2Start, ppa2End, s.possible(), s.earned(), s.overdue(),
            s.late(), s.requiredCount(), s.uncreditedCount());
    }
}
