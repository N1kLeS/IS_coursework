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

@Repository
public class FactRepository {
    private final JdbcTemplate db;

    public FactRepository(JdbcTemplate db) {
        this.db = db;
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
