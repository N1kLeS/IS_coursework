package ru.itmo.student.repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.itmo.common.Fact;
import ru.itmo.common.GenerationCandidate;

@Repository
public class FactRepository {
    private final JdbcTemplate db;

    public FactRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Optional<GenerationCandidate> candidate() {
        return db.query("""
            WITH selected AS (
                SELECT p.student_id, p.course_id, c.pass_points
                FROM student.publishable_courses p
                JOIN student.course c ON c.id = p.course_id
                WHERE (statement_timestamp() >= p.starts_at AND statement_timestamp() < p.session_ends_at)
                   OR (statement_timestamp() >= p.ppa1_starts_at AND statement_timestamp() < p.ppa1_ends_at)
                   OR (statement_timestamp() >= p.ppa2_starts_at AND statement_timestamp() < p.ppa2_ends_at)
                ORDER BY random() LIMIT 1
            )
            SELECT s.*, m.earned, m.uncredited_count, point.id, point.max_points, point.points, point.credited
            FROM selected s
            CROSS JOIN LATERAL student.checkpoint_metrics(s.student_id, s.course_id, statement_timestamp()) m
            LEFT JOIN LATERAL (
                SELECT c.id, c.max_points, coalesce(f.points, 0) AS points, coalesce(f.credited, false) AS credited
                FROM student.checkpoint c
                LEFT JOIN LATERAL (
                    SELECT points, credited FROM student.study_fact
                    WHERE student_id = s.student_id AND course_id = s.course_id
                      AND checkpoint_id = c.id AND kind = 'POINT' AND occurred_at <= statement_timestamp()
                    ORDER BY occurred_at DESC, id DESC LIMIT 1
                ) f ON true
                WHERE c.course_id = s.course_id
                  AND ((c.mandatory AND NOT coalesce(f.credited, false))
                       OR coalesce(f.points, 0) < c.max_points)
                ORDER BY (c.mandatory AND NOT coalesce(f.credited, false)) DESC, random() LIMIT 1
            ) point ON true
            """, (rs, row) -> new GenerationCandidate(rs.getInt("student_id"), rs.getInt("course_id"),
                rs.getBigDecimal("pass_points"), rs.getBigDecimal("earned"), rs.getLong("uncredited_count"),
                rs.getObject("id", Integer.class), rs.getBigDecimal("max_points"), rs.getBigDecimal("points"),
                rs.getBoolean("credited")))
            .stream().findFirst();
    }

    public Optional<Fact> findById(UUID id) {
        return db.query("SELECT * FROM student.study_fact WHERE id = ?", FactRepository::map, id)
            .stream().findFirst();
    }

    public int insert(Fact input) {
        return db.update("""
            INSERT INTO student.study_fact
                (id, student_id, course_id, kind, occurred_at, checkpoint_id, points, credited, new_status, reason, invalidates)
            VALUES (?, ?, ?, ?::student.fact_kind, ?, ?, ?, ?, ?::student.study_status, ?, ?)
            ON CONFLICT (id) DO NOTHING
            """, input.id(), input.studentId(), input.courseId(), input.kind(), input.occurredAt().atOffset(ZoneOffset.UTC),
            input.checkpointId(), input.points(), input.credited(), input.newStatus(), input.reason(), input.invalidates());
    }

    public boolean tryLockPublisher() {
        return Boolean.TRUE.equals(db.queryForObject("SELECT pg_try_advisory_xact_lock(27082261)", Boolean.class));
    }

    public List<Fact> unpublished() {
        return db.query("""
            SELECT * FROM student.study_fact WHERE published_at IS NULL
            ORDER BY occurred_at, id LIMIT 20
            """, FactRepository::map);
    }

    public void markPublished(UUID id) {
        db.update("UPDATE student.study_fact SET published_at = clock_timestamp() WHERE id = ?", id);
    }

    private static Fact map(ResultSet rs, int row) throws SQLException {
        return new Fact(rs.getObject("id", UUID.class), rs.getInt("student_id"),
            rs.getObject("course_id", Integer.class), rs.getString("kind"),
            rs.getObject("occurred_at", OffsetDateTime.class).toInstant(),
            rs.getObject("checkpoint_id", Integer.class), rs.getBigDecimal("points"),
            rs.getObject("credited", Boolean.class), rs.getString("new_status"),
            rs.getString("reason"), rs.getBoolean("invalidates"));
    }
}
