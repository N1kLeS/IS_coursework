package ru.itmo.student.repository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import ru.itmo.common.Snapshot;
import ru.itmo.student.dto.Checkpoint;

@Repository
public class AcademicRepository {
    private static final String CHECKPOINTS = """
        SELECT id, course_id AS "courseId", code, title, point_type AS "pointType",
               max_points AS "maxPoints", due_at AS "dueAt", mandatory
        FROM student.checkpoint WHERE course_id = ?
        """;
    private static final String COURSE_FIELDS = """
        SELECT c.id, c.term_id AS "termId", c.title, c.pass_points AS "passPoints",
               c.frozen_at AS "frozenAt"
        """;
    private final JdbcTemplate db;

    public AcademicRepository(JdbcTemplate db) {
        this.db = db;
    }

    public Integer createCourse(int termId, String title, BigDecimal passPoints, List<Integer> groupIds, String points) {
        return db.queryForObject("SELECT student.create_course(?, ?, ?, ?::integer[], ?::jsonb)",
            Integer.class, termId, title, passPoints, groupIds.toArray(Integer[]::new), points);
    }

    public List<Snapshot> snapshot(int studentId, int courseId, Instant effectiveAt) {
        return db.query("""
            SELECT c.title, c.pass_points, t.starts_at, t.session_starts_at, t.session_ends_at,
                   t.ppa1_starts_at, t.ppa1_ends_at, t.ppa2_starts_at, t.ppa2_ends_at, m.*,
                   EXISTS (SELECT 1 FROM student.publishable_courses p
                           WHERE p.student_id = s.id AND p.course_id = c.id) AS publishable
            FROM student.student s
            JOIN student.course_group g ON g.group_id = s.group_id
            JOIN student.course c ON c.id = g.course_id
            JOIN student.academic_term t ON t.id = c.term_id
            CROSS JOIN LATERAL student.checkpoint_metrics(s.id, c.id, ?) m
            WHERE s.id = ? AND c.id = ?
            """, (rs, row) -> new Snapshot(
                rs.getString("title"), rs.getBigDecimal("pass_points"), rs.getBoolean("publishable"),
                rs.getObject("starts_at", OffsetDateTime.class).toInstant(),
                rs.getObject("session_starts_at", OffsetDateTime.class).toInstant(),
                rs.getObject("session_ends_at", OffsetDateTime.class).toInstant(),
                rs.getObject("ppa1_starts_at", OffsetDateTime.class).toInstant(),
                rs.getObject("ppa1_ends_at", OffsetDateTime.class).toInstant(),
                rs.getObject("ppa2_starts_at", OffsetDateTime.class).toInstant(),
                rs.getObject("ppa2_ends_at", OffsetDateTime.class).toInstant(),
                rs.getBigDecimal("possible"), rs.getBigDecimal("earned"), rs.getBigDecimal("overdue"),
                rs.getBigDecimal("late"), rs.getLong("required_count"), rs.getLong("uncredited_count")),
            effectiveAt.atOffset(ZoneOffset.UTC), studentId, courseId);
    }

    public List<Map<String, Object>> groups() {
        return db.queryForList("SELECT id, code FROM student.study_group ORDER BY id");
    }

    public List<Map<String, Object>> terms() {
        return db.queryForList("""
            SELECT id, year_start AS "yearStart", semester, starts_at AS "startsAt",
                   session_starts_at AS "sessionStartsAt", session_ends_at AS "sessionEndsAt",
                   ppa1_starts_at AS "ppa1StartsAt", ppa1_ends_at AS "ppa1EndsAt",
                   ppa2_starts_at AS "ppa2StartsAt", ppa2_ends_at AS "ppa2EndsAt"
            FROM student.academic_term ORDER BY starts_at
            """);
    }

    public List<Map<String, Object>> courses() {
        return db.queryForList(COURSE_FIELDS + "FROM student.course c ORDER BY c.id");
    }

    public List<Map<String, Object>> studentCourses(int studentId) {
        return db.queryForList(COURSE_FIELDS + """
            , EXISTS (SELECT 1 FROM student.publishable_courses p
                      WHERE p.student_id = c.student_id AND p.course_id = c.id) AS publishable
            FROM student.eligible_courses c WHERE c.student_id = ? ORDER BY c.id
            """, studentId);
    }

    public Optional<Map<String, Object>> findCourse(int id) {
        return db.queryForList(COURSE_FIELDS + "FROM student.course c WHERE c.id = ?", id).stream().findFirst();
    }

    public List<Integer> groupIds(int id) {
        return db.queryForList(
            "SELECT group_id FROM student.course_group WHERE course_id = ? ORDER BY group_id", Integer.class, id);
    }

    public void freeze(int studentId, int courseId) {
        db.update("""
            UPDATE student.editable_courses SET frozen_at = clock_timestamp()
            WHERE id = ? AND EXISTS (
                SELECT 1 FROM student.publishable_courses WHERE student_id = ? AND course_id = ?
            )
            """, courseId, studentId, courseId);
    }

    public boolean isFrozen(int courseId) {
        Boolean frozen = db.queryForObject("SELECT frozen_at IS NOT NULL FROM student.course WHERE id = ?",
            Boolean.class, courseId);
        return Boolean.TRUE.equals(frozen);
    }

    public List<Map<String, Object>> checkpoints(int id) {
        return db.queryForList(CHECKPOINTS + "ORDER BY id", id);
    }

    public int edit(int id, String title, BigDecimal passPoints) {
        return db.update("""
            UPDATE student.editable_courses SET title = ?, pass_points = ? WHERE id = ?
            """, title, passPoints, id);
    }

    public int addPoint(int id, Checkpoint point) {
        return Objects.requireNonNull(db.queryForObject("""
            INSERT INTO student.checkpoint (course_id, code, title, point_type, max_points, due_at, mandatory)
            VALUES (?, ?, ?, ?, ?, ?, ?) RETURNING id
            """, Integer.class, id, point.code(), point.title(), point.pointType(), point.maxPoints(),
            point.dueAt().atOffset(ZoneOffset.UTC), point.mandatory()));
    }

    public int editPoint(int id, int checkpointId, Checkpoint point) {
        return db.update("""
            UPDATE student.checkpoint SET code = ?, title = ?, point_type = ?, max_points = ?, due_at = ?, mandatory = ?
            WHERE course_id = ? AND id = ?
            """, point.code(), point.title(), point.pointType(), point.maxPoints(),
            point.dueAt().atOffset(ZoneOffset.UTC), point.mandatory(), id, checkpointId);
    }

    public BigDecimal awarded(int id, int checkpointId) {
        return db.queryForObject("""
            SELECT max(points) FROM student.study_fact WHERE course_id = ? AND checkpoint_id = ?
            """, BigDecimal.class, id, checkpointId);
    }

    public int deletePoint(int id, int checkpointId) {
        return db.update("DELETE FROM student.checkpoint WHERE course_id = ? AND id = ?", id, checkpointId);
    }

    public Map<String, Object> point(int id, int pointId) {
        return db.queryForMap(CHECKPOINTS + "AND id = ?", id, pointId);
    }

    public Boolean attainable(int id) {
        return db.queryForObject("""
            SELECT pass_points <= coalesce((SELECT sum(max_points) FROM student.checkpoint WHERE course_id = ?), 0)
            FROM student.course WHERE id = ?
            """, Boolean.class, id, id);
    }
}
