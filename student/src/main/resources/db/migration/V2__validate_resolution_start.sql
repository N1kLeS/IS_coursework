-- Bet сопоставляет итоговый факт с прогнозом только с начала семестра.
CREATE FUNCTION student.validate_resolution_start() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (
        SELECT 1 FROM student.course c
        JOIN student.academic_term t ON t.id = c.term_id
        WHERE c.id = NEW.course_id AND NEW.occurred_at < t.starts_at
    ) THEN
        RAISE EXCEPTION 'Дата отчисления или реструктуризации не может быть раньше начала семестра.';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER resolution_start_check
AFTER INSERT ON student.study_fact
FOR EACH ROW WHEN (NEW.kind IN ('DISMISSAL', 'RESTRUCTURING'))
EXECUTE FUNCTION student.validate_resolution_start();
