BEGIN;
CREATE SCHEMA bet;
SET LOCAL search_path = bet, pg_catalog;

CREATE TYPE account_role AS ENUM ('STUDENT', 'ADMIN');
CREATE TYPE event_status AS ENUM ('OPEN', 'WAITING', 'SETTLED', 'CANCELLED');
CREATE TYPE outcome_code AS ENUM ('SESSION', 'PPA1', 'PPA2', 'RESTRUCTURING', 'DISMISSAL');
CREATE TYPE stake_status AS ENUM ('ACTIVE', 'WON', 'LOST', 'REFUNDED');
CREATE TYPE operation_kind AS ENUM ('INITIAL', 'STAKE', 'PAYOUT', 'REFUND');

CREATE TABLE account (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    login text NOT NULL UNIQUE CHECK (login = lower(btrim(login)) AND login <> ''),
    password_hash text NOT NULL CHECK (length(password_hash) >= 50),
    student_ref integer UNIQUE CHECK (student_ref > 0),
    role account_role NOT NULL DEFAULT 'STUDENT',
    balance numeric NOT NULL DEFAULT 0 CHECK (balance >= 0 AND balance < 'Infinity' AND balance = round(balance, 4)),
    CHECK (role <> 'STUDENT' OR student_ref IS NOT NULL)
);

CREATE TYPE fact_kind AS ENUM ('POINT', 'PASS', 'RESTRUCTURING', 'DISMISSAL', 'STATUS');

CREATE TABLE fact_inbox (
    id uuid PRIMARY KEY,
    student_ref integer NOT NULL CHECK (student_ref > 0),
    course_ref integer CHECK (course_ref > 0),
    kind fact_kind NOT NULL,
    occurred_at timestamptz NOT NULL,
    received_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    payload jsonb NOT NULL CHECK (jsonb_typeof(payload) = 'object'),
    CHECK (isfinite(occurred_at) AND occurred_at <= received_at),
    CHECK ((kind = 'STATUS') = (course_ref IS NULL))
);

CREATE TABLE forecast_event (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    student_ref integer NOT NULL CHECK (student_ref > 0),
    course_ref integer NOT NULL CHECK (course_ref > 0),
    course_title text NOT NULL CHECK (btrim(course_title) <> ''),
    description text NOT NULL CHECK (btrim(description) <> ''),
    created_by integer NOT NULL REFERENCES account,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    starts_at timestamptz NOT NULL,
    session_ends_at timestamptz NOT NULL,
    ppa1_starts_at timestamptz NOT NULL,
    ppa1_ends_at timestamptz NOT NULL,
    ppa2_starts_at timestamptz NOT NULL,
    ppa2_ends_at timestamptz NOT NULL,
    opens_at timestamptz NOT NULL,
    closes_at timestamptz NOT NULL,
    status event_status NOT NULL DEFAULT 'OPEN',
    result_code outcome_code,
    terminal_fact_id uuid REFERENCES fact_inbox,
    finished_at timestamptz,
    cancel_reason text,
    UNIQUE (student_ref, course_ref),
    CHECK (starts_at < session_ends_at AND session_ends_at <= ppa1_starts_at AND ppa1_starts_at < ppa1_ends_at
        AND ppa1_ends_at <= ppa2_starts_at AND ppa2_starts_at < ppa2_ends_at),
    CHECK (starts_at <= opens_at AND opens_at < closes_at AND closes_at <= ppa2_ends_at),
    CHECK (
      (status IN ('OPEN','WAITING') AND result_code IS NULL AND finished_at IS NULL
          AND cancel_reason IS NULL AND terminal_fact_id IS NULL)
      OR (status = 'SETTLED' AND result_code IS NOT NULL AND finished_at IS NOT NULL
          AND cancel_reason IS NULL AND terminal_fact_id IS NOT NULL)
      OR (status = 'CANCELLED' AND result_code IS NULL AND finished_at IS NOT NULL
          AND NULLIF(btrim(cancel_reason), '') IS NOT NULL)
    )
);

CREATE TABLE event_outcome (
    event_id integer REFERENCES forecast_event,
    code outcome_code,
    coefficient numeric(4,2) NOT NULL CHECK (coefficient = 0 OR coefficient BETWEEN 1 AND 20),
    PRIMARY KEY (event_id, code)
);
ALTER TABLE forecast_event ADD FOREIGN KEY (id, result_code) REFERENCES event_outcome (event_id, code);

CREATE TABLE stake (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id integer NOT NULL REFERENCES account,
    event_id integer NOT NULL,
    code outcome_code NOT NULL,
    request_id uuid NOT NULL,
    amount numeric(12,2) NOT NULL CHECK (amount > 0 AND amount <> 'NaN'),
    fixed_coefficient numeric(4,2) NOT NULL CHECK (fixed_coefficient BETWEEN 1 AND 20),
    placed_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    status stake_status NOT NULL DEFAULT 'ACTIVE',
    payout numeric(16,4),
    FOREIGN KEY (event_id, code) REFERENCES event_outcome (event_id, code),
    UNIQUE (account_id, request_id),
    UNIQUE (account_id, id),
    CHECK ((status = 'ACTIVE' AND payout IS NULL)
        OR (status = 'WON' AND payout IS NOT NULL AND payout = amount * fixed_coefficient)
        OR (status = 'LOST' AND payout IS NOT NULL AND payout = 0)
        OR (status = 'REFUNDED' AND payout IS NOT NULL AND payout = amount))
);

CREATE TABLE point_operation (
    id bigint GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id integer NOT NULL REFERENCES account,
    stake_id integer,
    kind operation_kind NOT NULL,
    amount numeric NOT NULL CHECK (abs(amount) < 'Infinity' AND amount = round(amount, 4)),
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    FOREIGN KEY (account_id, stake_id) REFERENCES stake (account_id, id),
    UNIQUE (stake_id, kind),
    CHECK ((kind = 'INITIAL' AND amount >= 0 AND stake_id IS NULL)
        OR (kind = 'STAKE' AND amount < 0 AND stake_id IS NOT NULL)
        OR (kind IN ('PAYOUT', 'REFUND') AND amount > 0 AND stake_id IS NOT NULL))
);
CREATE UNIQUE INDEX point_operation_one_initial ON point_operation (account_id) WHERE kind = 'INITIAL';
CREATE UNIQUE INDEX point_operation_one_credit ON point_operation (stake_id) WHERE kind IN ('PAYOUT', 'REFUND');

CREATE TABLE notification (
    id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    account_id integer NOT NULL REFERENCES account,
    event_id integer NOT NULL REFERENCES forecast_event,
    created_at timestamptz NOT NULL DEFAULT clock_timestamp(),
    read_at timestamptz,
    UNIQUE (account_id, event_id),
    CHECK (read_at IS NULL OR read_at >= created_at)
);

CREATE FUNCTION search_text(value text)
RETURNS text
LANGUAGE sql IMMUTABLE AS $$
    SELECT translate(
        lower(value),
        'АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯ',
        'абвгдеёжзийклмнопрстуфхцчшщъыьэюя'
    );
$$;

CREATE INDEX forecast_status_closes ON forecast_event (status, closes_at, id);
CREATE INDEX forecast_course_status ON forecast_event (course_ref, status, closes_at, id);
CREATE INDEX forecast_search ON forecast_event USING gin (
    to_tsvector('pg_catalog.russian', bet.search_text(course_title || ' ' || description))
);
CREATE INDEX stake_by_event_active ON stake (event_id, account_id, id) WHERE status = 'ACTIVE';
CREATE INDEX stake_account_history ON stake (account_id, placed_at DESC, id DESC);
CREATE INDEX stake_account_active ON stake (account_id, placed_at DESC, id DESC) WHERE status = 'ACTIVE';
CREATE INDEX point_operation_account_history ON point_operation (account_id, created_at DESC, id DESC);

CREATE FUNCTION outcome_deadline(e bet.forecast_event, p_code bet.outcome_code)
RETURNS timestamptz
LANGUAGE sql IMMUTABLE AS $$
    SELECT CASE p_code
        WHEN 'SESSION' THEN e.session_ends_at
        WHEN 'PPA1' THEN e.ppa1_ends_at
        ELSE e.ppa2_ends_at
    END;
$$;

CREATE VIEW editable_events AS
SELECT id, description
FROM forecast_event
WHERE status IN ('OPEN', 'WAITING');

CREATE VIEW editable_windows AS
SELECT id, opens_at, closes_at
FROM forecast_event e
WHERE status = 'OPEN' AND closes_at > clock_timestamp()
  AND NOT EXISTS (
      SELECT 1 FROM stake s WHERE s.event_id = e.id AND s.status = 'ACTIVE'
  );

CREATE VIEW due_events AS
SELECT id, status
FROM forecast_event
WHERE status = 'OPEN' AND closes_at <= statement_timestamp();

CREATE FUNCTION guard_stake() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, bet, pg_temp AS $$
DECLARE
    e forecast_event%ROWTYPE;
    current_coefficient numeric;
    checked_at timestamptz;
BEGIN
    IF TG_OP = 'INSERT' THEN
        SELECT * INTO STRICT e FROM forecast_event WHERE id = NEW.event_id FOR UPDATE;
        PERFORM 1 FROM account WHERE id = NEW.account_id AND student_ref IS NOT NULL FOR UPDATE;
        IF NOT FOUND THEN RAISE EXCEPTION 'Student account required'; END IF;

        SELECT coefficient INTO STRICT current_coefficient
        FROM event_outcome WHERE event_id = NEW.event_id AND code = NEW.code FOR SHARE;
        checked_at := clock_timestamp();
        IF e.status <> 'OPEN' OR NEW.placed_at < e.opens_at OR NEW.placed_at > checked_at
            OR checked_at >= e.closes_at OR checked_at >= outcome_deadline(e, NEW.code)
            OR current_coefficient <= 0
            OR NEW.status <> 'ACTIVE' THEN
            RAISE EXCEPTION 'Betting is closed for this outcome';
        END IF;
        IF NEW.fixed_coefficient <> current_coefficient THEN
            RAISE EXCEPTION 'Coefficient does not match the outcome';
        END IF;
        INSERT INTO point_operation (account_id, stake_id, kind, amount)
        VALUES (NEW.account_id, NEW.id, 'STAKE', -NEW.amount);
        RETURN NEW;
    END IF;
    IF TG_OP = 'DELETE' THEN
        RAISE EXCEPTION 'Stakes cannot be deleted';
    END IF;

    IF OLD.status <> 'ACTIVE' OR NEW.status = 'ACTIVE'
       OR NEW.id <> OLD.id
       OR NEW.account_id <> OLD.account_id
       OR NEW.event_id <> OLD.event_id
       OR NEW.code <> OLD.code
       OR NEW.request_id <> OLD.request_id
       OR NEW.amount <> OLD.amount
       OR NEW.placed_at <> OLD.placed_at
       OR NEW.fixed_coefficient <> OLD.fixed_coefficient THEN
        RAISE EXCEPTION 'Stake terms or finalized stake cannot be changed';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER stake_guard AFTER INSERT OR UPDATE OR DELETE ON stake
FOR EACH ROW EXECUTE FUNCTION guard_stake();

CREATE FUNCTION apply_point_operation() RETURNS trigger
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, bet, pg_temp AS $$
DECLARE s stake%ROWTYPE;
BEGIN
    IF TG_OP <> 'INSERT' THEN
        RAISE EXCEPTION 'Point operations are append-only';
    END IF;
    IF NEW.kind <> 'INITIAL' THEN
        SELECT * INTO STRICT s FROM stake WHERE id = NEW.stake_id AND account_id = NEW.account_id;
        IF NOT (
            (NEW.kind = 'STAKE' AND s.status = 'ACTIVE' AND NEW.amount = -s.amount)
            OR (NEW.kind = 'PAYOUT' AND s.status = 'WON' AND NEW.amount = s.payout)
            OR (NEW.kind = 'REFUND' AND s.status = 'REFUNDED' AND NEW.amount = s.amount)
        ) THEN
            RAISE EXCEPTION 'Point operation does not match the stake';
        END IF;
    END IF;
    UPDATE account SET balance = balance + NEW.amount
    WHERE id = NEW.account_id AND balance + NEW.amount >= 0;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Insufficient balance or missing account';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER point_operation_apply AFTER INSERT OR UPDATE OR DELETE ON point_operation
FOR EACH ROW EXECUTE FUNCTION apply_point_operation();

CREATE FUNCTION publish_event(
    p_admin integer, p_student integer, p_course integer, p_title text, p_description text,
    p_start timestamptz, p_session_end timestamptz, p_ppa1_start timestamptz, p_ppa1_end timestamptz,
    p_ppa2_start timestamptz, p_ppa2_end timestamptz, p_open timestamptz,
    p_close timestamptz
) RETURNS integer LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, bet, pg_temp AS $$
DECLARE published forecast_event%ROWTYPE;
BEGIN
    PERFORM 1 FROM account WHERE id = p_admin AND role = 'ADMIN';
    IF NOT FOUND THEN
        RAISE EXCEPTION 'Administrator role required';
    END IF;
    IF p_close <= clock_timestamp() THEN
        RAISE EXCEPTION 'Betting deadline has already passed';
    END IF;
    INSERT INTO forecast_event (student_ref, course_ref, course_title, description,
        created_by, starts_at, session_ends_at, ppa1_starts_at, ppa1_ends_at,
        ppa2_starts_at, ppa2_ends_at, opens_at, closes_at)
    VALUES (p_student, p_course, p_title, p_description, p_admin, p_start, p_session_end,
        p_ppa1_start, p_ppa1_end, p_ppa2_start, p_ppa2_end,
        p_open, p_close) RETURNING * INTO published;

    INSERT INTO event_outcome (event_id, code, coefficient)
    SELECT published.id, outcome.code,
           CASE WHEN published.created_at < outcome_deadline(published, outcome.code) THEN 2 ELSE 0 END
    FROM unnest(enum_range(NULL::outcome_code)) AS outcome(code);

    RETURN published.id;
END;
$$;

CREATE FUNCTION place_stake(p_account integer, p_event integer, p_code outcome_code,
    p_amount numeric, p_request uuid)
RETURNS bet.stake LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, bet, pg_temp AS $$
DECLARE s stake%ROWTYPE;
BEGIN
    IF p_amount IS NULL OR p_amount NOT BETWEEN 0.01 AND 9999999999.99 OR p_amount <> round(p_amount, 2) THEN
        RAISE EXCEPTION 'Invalid stake amount';
    END IF;
    PERFORM 1 FROM forecast_event WHERE id = p_event FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Forecast not found'; END IF;
    PERFORM 1 FROM account WHERE id = p_account AND student_ref IS NOT NULL FOR UPDATE;
    IF NOT FOUND THEN RAISE EXCEPTION 'Student account required'; END IF;
    SELECT * INTO s FROM stake WHERE account_id = p_account AND request_id = p_request;
    IF FOUND THEN
        IF s.event_id <> p_event OR s.code IS DISTINCT FROM p_code OR s.amount <> p_amount THEN
            RAISE EXCEPTION 'Conflicting reuse of stake request UUID';
        END IF;
        RETURN s;
    END IF;
    SELECT coefficient INTO STRICT s.fixed_coefficient
    FROM event_outcome WHERE event_id = p_event AND code = p_code FOR SHARE;
    IF s.fixed_coefficient <= 0 THEN
        RAISE EXCEPTION 'Betting is closed for this outcome';
    END IF;

    INSERT INTO stake (account_id, event_id, code, amount, request_id, fixed_coefficient)
    VALUES (p_account, p_event, p_code, p_amount, p_request, s.fixed_coefficient)
    RETURNING * INTO s;
    RETURN s;
END;
$$;

CREATE VIEW market AS
SELECT e.id AS event_id, o.code,
       CASE WHEN e.status = 'OPEN' AND statement_timestamp() >= e.opens_at
                 AND statement_timestamp() < e.closes_at
                 AND statement_timestamp() < outcome_deadline(e, o.code)
            THEN o.coefficient ELSE 0 END AS coefficient
FROM event_outcome o JOIN forecast_event e ON e.id = o.event_id;

CREATE PROCEDURE finish_event(
    p_event integer, p_fact uuid, p_reason text DEFAULT NULL, p_admin integer DEFAULT NULL
)
LANGUAGE plpgsql SECURITY DEFINER SET search_path = pg_catalog, bet, pg_temp AS $$
DECLARE
    e forecast_event%ROWTYPE;
    f fact_inbox%ROWTYPE;
    result outcome_code;
    cancellation_reason text := btrim(p_reason);
BEGIN
    SELECT * INTO STRICT e FROM forecast_event WHERE id = p_event FOR UPDATE;

    IF p_fact IS NULL AND cancellation_reason IS NOT NULL
       AND NOT EXISTS (SELECT 1 FROM account WHERE id = p_admin AND role = 'ADMIN') THEN
        RAISE EXCEPTION 'Administrator role required';
    END IF;

    IF e.status IN ('SETTLED', 'CANCELLED') THEN
        IF e.terminal_fact_id IS NOT DISTINCT FROM p_fact
           AND e.cancel_reason IS NOT DISTINCT FROM cancellation_reason THEN
            RETURN;
        END IF;
        RAISE EXCEPTION 'Forecast is already finalized';
    END IF;

    IF p_fact IS NOT NULL THEN
        SELECT * INTO STRICT f FROM fact_inbox WHERE id = p_fact;
        IF f.student_ref <> e.student_ref
           OR (f.course_ref IS NOT NULL AND f.course_ref <> e.course_ref)
           OR f.occurred_at < e.starts_at THEN
            RAISE EXCEPTION 'Academic fact does not relate to the forecast';
        END IF;
    END IF;

    IF cancellation_reason IS NULL THEN
        IF f.course_ref IS DISTINCT FROM e.course_ref THEN
            RAISE EXCEPTION 'A confirmed course result is required';
        END IF;

        IF f.kind = 'PASS' THEN
            IF f.occurred_at < e.session_ends_at THEN
                result := 'SESSION';
            ELSIF f.occurred_at >= e.ppa1_starts_at AND f.occurred_at < e.ppa1_ends_at THEN
                result := 'PPA1';
            ELSIF f.occurred_at >= e.ppa2_starts_at AND f.occurred_at < e.ppa2_ends_at THEN
                result := 'PPA2';
            END IF;
        ELSIF f.kind = 'RESTRUCTURING' THEN
            result := 'RESTRUCTURING';
        ELSIF f.kind = 'DISMISSAL' THEN
            result := 'DISMISSAL';
        END IF;

        IF result IS NULL THEN
            RAISE EXCEPTION 'Fact does not determine a valid outcome';
        END IF;
    ELSIF cancellation_reason = '' THEN
        RAISE EXCEPTION 'Cancellation reason is required';
    ELSIF p_fact IS NOT NULL AND (f.kind <> 'STATUS'
          OR f.payload->'invalidates' IS DISTINCT FROM CAST('true' AS jsonb)
          OR COALESCE(f.payload->>'new_status', '') NOT IN (
              'ACADEMIC_LEAVE', 'TRANSFERRED', 'VOLUNTARY_WITHDRAWAL'
          )) THEN
        RAISE EXCEPTION 'Cancellation requires a qualifying status fact';
    END IF;

    PERFORM a.id
    FROM account a
    WHERE a.id IN (SELECT account_id FROM stake WHERE event_id = p_event AND status = 'ACTIVE')
    ORDER BY a.id
    FOR UPDATE;

    IF result IS NULL THEN
        UPDATE stake
        SET status = 'REFUNDED', payout = amount
        WHERE event_id = p_event AND status = 'ACTIVE';

        INSERT INTO point_operation (account_id, stake_id, kind, amount)
        SELECT account_id, id, 'REFUND', payout
        FROM stake
        WHERE event_id = p_event AND status = 'REFUNDED';

        INSERT INTO notification (account_id, event_id)
        SELECT DISTINCT account_id, p_event
        FROM stake
        WHERE event_id = p_event AND status = 'REFUNDED';

        UPDATE forecast_event
        SET status = 'CANCELLED', finished_at = clock_timestamp(),
            terminal_fact_id = p_fact, cancel_reason = cancellation_reason
        WHERE id = p_event;
    ELSE
        UPDATE stake
        SET status = 'WON', payout = amount * fixed_coefficient
        WHERE event_id = p_event AND status = 'ACTIVE' AND code = result;

        UPDATE stake
        SET status = 'LOST', payout = 0
        WHERE event_id = p_event AND status = 'ACTIVE';

        INSERT INTO point_operation (account_id, stake_id, kind, amount)
        SELECT account_id, id, 'PAYOUT', payout
        FROM stake
        WHERE event_id = p_event AND status = 'WON';

        UPDATE forecast_event
        SET status = 'SETTLED', finished_at = clock_timestamp(),
            terminal_fact_id = p_fact, result_code = result
        WHERE id = p_event;
    END IF;
END;
$$;

REVOKE EXECUTE ON ALL ROUTINES IN SCHEMA bet FROM PUBLIC;

DO $$
DECLARE
    app_role text := current_setting('itmo.app_role', true);
BEGIN
    IF app_role IS NOT NULL AND app_role <> '' THEN
        EXECUTE format('GRANT USAGE ON SCHEMA bet TO %I', app_role);
        EXECUTE format('GRANT SELECT ON ALL TABLES IN SCHEMA bet TO %I', app_role);
        EXECUTE format('GRANT EXECUTE ON ALL ROUTINES IN SCHEMA bet TO %I', app_role);
        EXECUTE format('GRANT INSERT (login, password_hash, student_ref) ON bet.account TO %I', app_role);
        EXECUTE format('GRANT INSERT (account_id, kind, amount) ON bet.point_operation TO %I', app_role);
        EXECUTE format('GRANT INSERT ON bet.fact_inbox TO %I', app_role);
        EXECUTE format('GRANT UPDATE (read_at) ON bet.notification TO %I', app_role);
        EXECUTE format('GRANT UPDATE (coefficient) ON bet.event_outcome TO %I', app_role);
        EXECUTE format('GRANT UPDATE (description) ON bet.editable_events TO %I', app_role);
        EXECUTE format('GRANT UPDATE (opens_at, closes_at) ON bet.editable_windows TO %I', app_role);
        EXECUTE format('GRANT UPDATE (status) ON bet.due_events TO %I', app_role);
    END IF;
END;
$$;

COMMIT;
