BEGIN;

SET LOCAL search_path = student, pg_catalog;
SET LOCAL TIME ZONE 'Europe/Moscow';

INSERT INTO academic_term (
    year_start, semester, starts_at, session_starts_at, session_ends_at,
    ppa1_starts_at, ppa1_ends_at, ppa2_starts_at, ppa2_ends_at
)
VALUES (
    EXTRACT(YEAR FROM CURRENT_DATE - 60),
    CASE WHEN EXTRACT(MONTH FROM CURRENT_DATE - 60) >= 7 THEN 'AUTUMN' ELSE 'SPRING' END,
    CURRENT_DATE - 60,
    CURRENT_DATE + 14,
    CURRENT_DATE + 35,
    CURRENT_DATE + 38,
    CURRENT_DATE + 52,
    CURRENT_DATE + 59,
    CURRENT_DATE + 66
);

INSERT INTO study_group (code)
VALUES ('DEMO-A'), ('DEMO-B');

INSERT INTO student (group_id, display_name)
VALUES (1, 'Студент А'), (2, 'Студент Б');

INSERT INTO course (term_id, title, pass_points)
VALUES (1, 'Информационные системы', 60);

INSERT INTO course_group (course_id, group_id)
VALUES (1, 1), (1, 2);

INSERT INTO checkpoint (course_id, code, title, point_type, max_points, due_at, mandatory)
VALUES
    (1, 'LAB', 'Лабораторная', 'LAB', 60,
        CURRENT_TIMESTAMP - INTERVAL '1 day', true),
    (1, 'TEST', 'Тест', 'TEST', 40, CURRENT_TIMESTAMP + INTERVAL '10 days', false);

INSERT INTO study_fact (id, student_id, course_id, checkpoint_id, kind, points, credited)
VALUES ('10000000-0000-4000-8000-000000000001', 1, 1, 1, 'POINT', 60, true);

UPDATE editable_courses
SET frozen_at = clock_timestamp()
WHERE id = 1 AND EXISTS (
    SELECT 1 FROM publishable_courses WHERE student_id = 1 AND course_id = 1
);

COMMIT;
