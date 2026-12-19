package ru.itmo.bet.repository;

import java.math.BigDecimal;
import java.time.*;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.itmo.bet.dto.Event;
import ru.itmo.common.Fact;
import ru.itmo.common.Snapshot;

@Repository
public class ForecastRepository {
    private final JdbcTemplate db;

    public ForecastRepository(JdbcTemplate db) {
        this.db = db;
    }

    private static OffsetDateTime utc(Instant time) {
        return time.atOffset(ZoneOffset.UTC);
    }

    public void lockStudent(int student) {
        db.queryForList("SELECT pg_advisory_xact_lock(1, ?)", student);
    }

    public int publish(int admin, int student, int course, String description, Snapshot s, Instant open, Instant close) {
        return db.queryForObject("SELECT bet.publish_event(?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
            Integer.class, admin, student, course, s.title(), description, utc(s.startsAt()), utc(s.sessionEndsAt()),
            utc(s.ppa1StartsAt()), utc(s.ppa1EndsAt()), utc(s.ppa2StartsAt()), utc(s.ppa2EndsAt()), utc(open), utc(close));
    }

    public Map<String, Object> place(int account, int event, String code, BigDecimal amount, UUID request) {
        return db.queryForMap("""
            SELECT id, event_id, code::text, amount, fixed_coefficient, placed_at, status::text, payout
            FROM bet.place_stake(?, ?, ?::bet.outcome_code, ?, ?)
            """, account, event, code, amount, request);
    }

    public void finish(int id, UUID fact, String reason, Integer admin) {
        db.update("CALL bet.finish_event(?, ?::uuid, ?::text, ?::integer)", id, fact, reason, admin);
    }

    public boolean lockEvent(int id) {
        return !db.queryForList("SELECT id FROM bet.editable_events WHERE id = ? FOR UPDATE", id).isEmpty();
    }

    public boolean describe(int id, String description) {
        return db.update("UPDATE bet.editable_events SET description = ? WHERE id = ?", description, id) == 1;
    }

    public boolean changeWindow(int id, Instant open, Instant close) {
        return db.update("""
            UPDATE bet.editable_windows SET opens_at = ?, closes_at = ?
            WHERE id = ? AND ? > clock_timestamp()
            """, utc(open), utc(close), id, utc(close)) == 1;
    }

    public void closeDue() {
        db.update("UPDATE bet.due_events SET status = 'WAITING'");
    }

    public List<Event> openEvents(Integer student, Integer course) {
        return db.query("""
            SELECT * FROM bet.forecast_event WHERE status = 'OPEN' AND closes_at > statement_timestamp()
            AND (?::integer IS NULL OR student_ref = ?) AND (?::integer IS NULL OR course_ref = ?)
            ORDER BY id
            """, (rs, row) -> new Event(rs.getInt("id"), rs.getInt("student_ref"), rs.getInt("course_ref"),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("starts_at").toInstant(),
                rs.getTimestamp("session_ends_at").toInstant(), rs.getTimestamp("ppa1_starts_at").toInstant(),
                rs.getTimestamp("ppa1_ends_at").toInstant(), rs.getTimestamp("ppa2_starts_at").toInstant(),
                rs.getTimestamp("ppa2_ends_at").toInstant()), student, student, course, course);
    }

    public List<Integer> affected(Fact f) {
        return db.queryForList("""
            SELECT id FROM bet.forecast_event WHERE student_ref = ? AND (?::integer IS NULL OR course_ref = ?)
              AND status IN ('OPEN','WAITING') AND starts_at <= ? ORDER BY id
            """, Integer.class, f.studentId(), f.courseId(), f.courseId(), utc(f.occurredAt()));
    }

    public boolean store(Fact f, String json) {
        return db.update("""
            INSERT INTO bet.fact_inbox(id, student_ref, course_ref, kind, occurred_at, payload)
            VALUES (?, ?, ?, ?::bet.fact_kind, ?, ?::jsonb) ON CONFLICT (id) DO NOTHING
            """, f.id(), f.studentId(), f.courseId(), f.kind(), utc(f.occurredAt()), json) == 1;
    }

    public void coefficients(int id, Map<String, BigDecimal> odds) {
        db.batchUpdate("""
            UPDATE bet.event_outcome SET coefficient = ?
            WHERE event_id = ? AND code = ?::bet.outcome_code AND coefficient <> ?
            """, odds.entrySet().stream().map(e ->
                new Object[]{e.getValue(), id, e.getKey(), e.getValue()}).toList());
    }
}
