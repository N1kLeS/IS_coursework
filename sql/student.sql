BEGIN;
CREATE SCHEMA student;
SET LOCAL search_path = student, pg_catalog;

CREATE TYPE study_status AS ENUM ('ACTIVE', 'ACADEMIC_LEAVE', 'TRANSFERRED', 'VOLUNTARY_WITHDRAWAL', 'ACADEMIC_DISMISSAL');
CREATE TYPE fact_kind AS ENUM ('POINT', 'PASS', 'RESTRUCTURING', 'DISMISSAL', 'STATUS');

CREATE DOMAIN study_points AS numeric
    CHECK (VALUE >= 0 AND VALUE < 'Infinity' AND VALUE = round(VALUE, 2));

CREATE TABLE academic_term (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    year_start smallint NOT NULL CHECK (year_start BETWEEN 2000 AND 2200),
    semester varchar(6) NOT NULL CHECK (semester IN ('AUTUMN', 'SPRING')),
    starts_at timestamptz NOT NULL,
    session_starts_at timestamptz NOT NULL,
    session_ends_at timestamptz NOT NULL,
    ppa1_starts_at timestamptz NOT NULL,
    ppa1_ends_at timestamptz NOT NULL,
    ppa2_starts_at timestamptz NOT NULL,
    ppa2_ends_at timestamptz NOT NULL,
    UNIQUE (year_start, semester),
    CHECK (starts_at < session_starts_at AND session_starts_at < session_ends_at
           AND session_ends_at <= ppa1_starts_at AND ppa1_starts_at < ppa1_ends_at
           AND ppa1_ends_at <= ppa2_starts_at AND ppa2_starts_at < ppa2_ends_at)
);

CREATE TABLE study_group (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code text NOT NULL UNIQUE CHECK (btrim(code) <> '')
);

CREATE TABLE student (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    group_id integer NOT NULL REFERENCES study_group,
    display_name text NOT NULL CHECK (btrim(display_name) <> ''),
    status study_status NOT NULL DEFAULT 'ACTIVE',
    status_at timestamptz
);

CREATE TABLE course (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    term_id integer NOT NULL REFERENCES academic_term,
    title text NOT NULL CHECK (btrim(title) <> ''),
    pass_points study_points NOT NULL CHECK (pass_points > 0),
    frozen_at timestamptz
);

CREATE TABLE course_group (
    course_id integer REFERENCES course,
    group_id integer REFERENCES study_group,
    PRIMARY KEY (course_id, group_id)
);

CREATE TABLE checkpoint (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    course_id integer NOT NULL REFERENCES course,
    code text NOT NULL CHECK (btrim(code) <> ''),
    title text NOT NULL CHECK (btrim(title) <> ''),
    point_type text NOT NULL CHECK (btrim(point_type) <> ''),
    max_points study_points NOT NULL CHECK (max_points > 0),
    due_at timestamptz NOT NULL,
    mandatory boolean NOT NULL,
    UNIQUE (course_id, code),
    UNIQUE (course_id, id)
);

CREATE TABLE study_fact (
    id uuid PRIMARY KEY,
    student_id integer NOT NULL REFERENCES student,
    course_id integer REFERENCES course,
    checkpoint_id integer,
    kind fact_kind NOT NULL,
    occurred_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    published_at timestamptz,
    points study_points,
    credited boolean,
    new_status study_status,
    reason text,
    invalidates boolean NOT NULL DEFAULT false,
    FOREIGN KEY (course_id, checkpoint_id) REFERENCES checkpoint (course_id, id),
    CHECK (isfinite(occurred_at)),
    CHECK (published_at IS NULL OR published_at >= occurred_at),
    CHECK ((kind = 'POINT' AND course_id IS NOT NULL AND checkpoint_id IS NOT NULL
                          AND points IS NOT NULL AND credited IS NOT NULL)
        OR (kind <> 'POINT' AND checkpoint_id IS NULL AND points IS NULL AND credited IS NULL)),
    CHECK ((kind = 'STATUS' AND course_id IS NULL AND new_status IS NOT NULL AND NULLIF(btrim(reason), '') IS NOT NULL)
        OR (kind <> 'STATUS' AND course_id IS NOT NULL AND new_status IS NULL AND reason IS NULL)),
    CHECK (NOT invalidates OR (kind = 'STATUS' AND new_status IN ('ACADEMIC_LEAVE', 'TRANSFERRED', 'VOLUNTARY_WITHDRAWAL')))
);

CREATE INDEX course_group_by_group ON course_group (group_id, course_id);
CREATE INDEX fact_point_history ON study_fact (student_id, course_id, checkpoint_id, occurred_at DESC, id DESC)
    WHERE kind = 'POINT';
CREATE UNIQUE INDEX fact_resolution ON study_fact (student_id, course_id)
    WHERE kind IN ('PASS', 'RESTRUCTURING', 'DISMISSAL');
CREATE INDEX fact_unpublished ON study_fact (occurred_at, id) WHERE published_at IS NULL;

CREATE FUNCTION guard_checkpoint() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, student, pg_temp AS $$
DECLARE
    course_id_to_check integer;
    c course%ROWTYPE;
    t academic_term%ROWTYPE;
BEGIN
    IF TG_OP = 'UPDATE' AND NEW.course_id <> OLD.course_id THEN
        RAISE EXCEPTION 'A checkpoint cannot be moved to another course';
    END IF;
    IF TG_OP = 'DELETE' THEN
        course_id_to_check := OLD.course_id;
    ELSE
        course_id_to_check := NEW.course_id;
    END IF;

    SELECT * INTO STRICT c
    FROM course
    WHERE id = course_id_to_check
    FOR UPDATE;
    IF c.frozen_at IS NOT NULL THEN
        RAISE EXCEPTION 'The published course is frozen';
    END IF;
    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    SELECT * INTO STRICT t FROM academic_term WHERE id = c.term_id;
    IF NEW.due_at < t.starts_at OR NEW.due_at >= t.ppa2_ends_at THEN
        RAISE EXCEPTION 'Checkpoint deadline must belong to the academic calendar';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER checkpoint_guard BEFORE INSERT OR UPDATE OR DELETE ON checkpoint
FOR EACH ROW EXECUTE FUNCTION guard_checkpoint();

CREATE VIEW editable_courses AS
SELECT id, term_id, title, pass_points, frozen_at
FROM course
WHERE frozen_at IS NULL;

CREATE FUNCTION create_course(p_term integer, p_title text, p_pass numeric,
    p_groups integer[], p_points jsonb)
RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, student, pg_temp AS $$
DECLARE new_id integer;
BEGIN
    IF p_groups IS NULL OR cardinality(p_groups) = 0
       OR p_points IS NULL OR jsonb_typeof(p_points) <> 'array' THEN
        RAISE EXCEPTION 'Course requires groups and checkpoints';
    END IF;
    INSERT INTO course(term_id, title, pass_points) VALUES (p_term, p_title, p_pass)
    RETURNING id INTO new_id;
    INSERT INTO course_group(course_id, group_id) SELECT new_id, unnest(p_groups);
    INSERT INTO checkpoint(course_id, code, title, point_type, max_points, due_at, mandatory)
    SELECT new_id, x.code, x.title, x.point_type, x.max_points, x.due_at, x.mandatory
    FROM jsonb_to_recordset(p_points) AS x(code text, title text, point_type text,
        max_points numeric, due_at timestamptz, mandatory boolean);
    IF COALESCE((SELECT sum(max_points) FROM checkpoint WHERE course_id = new_id), 0)
       < (SELECT pass_points FROM course WHERE id = new_id) THEN
        RAISE EXCEPTION 'Course must have checkpoints and an attainable pass threshold';
    END IF;
    RETURN new_id;
END;
$$;

CREATE VIEW eligible_courses AS
SELECT s.id AS student_id, c.*
FROM student s
JOIN course_group cg ON cg.group_id = s.group_id
JOIN course c ON c.id = cg.course_id
WHERE s.status = 'ACTIVE';

CREATE VIEW publishable_courses AS
SELECT c.student_id, c.id AS course_id, t.*
FROM eligible_courses c
JOIN academic_term t ON t.id = c.term_id
WHERE statement_timestamp() < t.ppa2_ends_at
  AND c.pass_points <= (SELECT sum(p.max_points) FROM checkpoint p WHERE p.course_id = c.id)
  AND NOT EXISTS (
      SELECT 1 FROM study_fact f
      WHERE f.student_id = c.student_id AND f.course_id = c.id
        AND f.kind IN ('PASS', 'RESTRUCTURING', 'DISMISSAL')
  );

CREATE FUNCTION checkpoint_metrics(p_student integer, p_course integer, p_at timestamptz)
RETURNS TABLE (possible numeric, earned numeric, overdue numeric, late numeric,
    required_count bigint, uncredited_count bigint)
LANGUAGE plpgsql STABLE SET search_path = student, pg_catalog AS $$
BEGIN
    RETURN QUERY SELECT COALESCE(sum(p.max_points),0), COALESCE(sum(latest.points),0),
        COALESCE(sum(p.max_points - COALESCE(latest.points,0))
            FILTER (WHERE p.due_at <= p_at AND NOT COALESCE(latest.credited,false)),0),
        COALESCE(sum(greatest(COALESCE(latest.points,0)-COALESCE(on_time.points,0),0)),0),
        count(*) FILTER (WHERE p.mandatory),
        count(*) FILTER (WHERE p.mandatory AND NOT COALESCE(latest.credited,false))
    FROM checkpoint p
    LEFT JOIN LATERAL (
        SELECT f.points, f.credited FROM study_fact f
        WHERE f.student_id = p_student AND f.course_id = p.course_id AND f.checkpoint_id = p.id
          AND f.kind = 'POINT' AND f.occurred_at <= p_at
        ORDER BY f.occurred_at DESC, f.id DESC LIMIT 1
    ) latest ON true
    LEFT JOIN LATERAL (
        SELECT f.points FROM study_fact f
        WHERE f.student_id = p_student AND f.course_id = p.course_id AND f.checkpoint_id = p.id
          AND f.kind = 'POINT' AND f.occurred_at < p.due_at AND f.occurred_at <= p_at
        ORDER BY f.occurred_at DESC, f.id DESC LIMIT 1
    ) on_time ON true
    WHERE p.course_id = p_course;
END;
$$;

CREATE FUNCTION validate_study_fact() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, student, pg_temp AS $$
DECLARE
    s student%ROWTYPE;
    maximum numeric;
    threshold numeric;
    t academic_term%ROWTYPE;
    metrics record;
BEGIN
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Academic facts cannot be deleted';
    END IF;

    IF TG_OP = 'UPDATE' THEN
        IF OLD.published_at IS NOT NULL OR NEW.published_at IS NULL
           OR (to_jsonb(NEW) - 'published_at') <> (to_jsonb(OLD) - 'published_at') THEN
            RAISE EXCEPTION 'Only the first publication can be marked';
        END IF;
        RETURN NEW;
    END IF;

    SELECT * INTO STRICT s FROM student WHERE id = NEW.student_id FOR UPDATE;
    IF NEW.course_id IS NOT NULL AND NOT EXISTS (
        SELECT 1 FROM course_group WHERE course_id = NEW.course_id AND group_id = s.group_id
    ) THEN
        RAISE EXCEPTION 'Course is not assigned to this student';
    END IF;
    IF NEW.kind = 'POINT' THEN
        SELECT max_points INTO STRICT maximum
        FROM checkpoint
        WHERE course_id = NEW.course_id AND id = NEW.checkpoint_id
        FOR SHARE;

        IF NEW.points > maximum THEN
            RAISE EXCEPTION 'Points exceed the checkpoint maximum';
        END IF;
    END IF;
    IF NEW.kind = 'PASS' THEN
        SELECT pass_points INTO STRICT threshold FROM course WHERE id = NEW.course_id;
        SELECT term.* INTO STRICT t
        FROM course c JOIN academic_term term ON term.id = c.term_id
        WHERE c.id = NEW.course_id;
        IF NOT (NEW.occurred_at >= t.starts_at AND NEW.occurred_at < t.session_ends_at
            OR NEW.occurred_at >= t.ppa1_starts_at AND NEW.occurred_at < t.ppa1_ends_at
            OR NEW.occurred_at >= t.ppa2_starts_at AND NEW.occurred_at < t.ppa2_ends_at) THEN
            RAISE EXCEPTION 'Pass must belong to an academic session';
        END IF;
        SELECT * INTO metrics
        FROM checkpoint_metrics(NEW.student_id, NEW.course_id, NEW.occurred_at);

        IF metrics.earned < threshold OR metrics.uncredited_count > 0 THEN
            RAISE EXCEPTION 'Pass requires the threshold and all mandatory checkpoints';
        END IF;
    END IF;
    IF NEW.kind = 'STATUS' AND (s.status_at IS NULL OR NEW.occurred_at > s.status_at) THEN
        UPDATE student SET status = NEW.new_status, status_at = NEW.occurred_at
        WHERE id = NEW.student_id;
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER study_fact_validation AFTER INSERT OR UPDATE OR DELETE ON study_fact
FOR EACH ROW EXECUTE FUNCTION validate_study_fact();

REVOKE EXECUTE ON ALL ROUTINES IN SCHEMA student FROM PUBLIC;

DO $$
DECLARE
    app_role text := current_setting('itmo.app_role', true);
BEGIN
    IF app_role IS NOT NULL AND app_role <> '' THEN
        EXECUTE format('GRANT USAGE ON SCHEMA student TO %I', app_role);
        EXECUTE format('GRANT SELECT ON ALL TABLES IN SCHEMA student TO %I', app_role);
        EXECUTE format('GRANT EXECUTE ON ALL ROUTINES IN SCHEMA student TO %I', app_role);
        EXECUTE format('GRANT UPDATE (title, pass_points, frozen_at) ON student.editable_courses TO %I', app_role);
        EXECUTE format('GRANT INSERT, UPDATE, DELETE ON student.checkpoint TO %I', app_role);
        EXECUTE format('GRANT INSERT, UPDATE (published_at) ON student.study_fact TO %I', app_role);
    END IF;
END;
$$;

COMMIT;
