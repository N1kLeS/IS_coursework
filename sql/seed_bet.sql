BEGIN;

SET LOCAL search_path = bet, pg_catalog;
SET LOCAL TIME ZONE 'Europe/Moscow';

WITH accounts AS (
    INSERT INTO account(login, password_hash, student_ref, role)
    VALUES ('demo-admin', repeat('x', 60), NULL, 'ADMIN'),
           ('demo-a', repeat('x', 60), 1, 'STUDENT'),
           ('demo-b', repeat('x', 60), 2, 'STUDENT')
    RETURNING id, role
)
INSERT INTO point_operation(account_id, kind, amount)
SELECT id, 'INITIAL', CASE WHEN role = 'STUDENT' THEN 1000 ELSE 0 END
FROM accounts;

SELECT publish_event(
    1, demo.student_id, 1, 'Информационные системы', demo.description,
    CURRENT_DATE - 60,
    CURRENT_DATE + 35,
    CURRENT_DATE + 38,
    CURRENT_DATE + 52,
    CURRENT_DATE + 59,
    CURRENT_DATE + 66,
    CURRENT_DATE - 1,
    CURRENT_DATE + 10
)
FROM (VALUES (1, 'Прогноз для студента А'), (2, 'Прогноз для студента Б'))
    AS demo(student_id, description);

COMMIT;
