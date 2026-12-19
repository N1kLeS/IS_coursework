package ru.itmo.bet.repository;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BetQueryRepository {
    private final NamedParameterJdbcTemplate jdbc;

    public BetQueryRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String EVENT = """
        SELECT id, student_ref, course_ref, course_title, description, created_by, created_at,
               starts_at, session_ends_at, ppa1_starts_at, ppa1_ends_at, ppa2_starts_at,
               ppa2_ends_at, opens_at, closes_at, status::text AS status,
               result_code::text AS result_code, finished_at, cancel_reason
        FROM bet.forecast_event
        """;

    public List<Map<String, Object>> events(Integer course, String status, String search) {
        String sql = EVENT + " WHERE 1=1";
        Map<String, Object> params = new HashMap<>();
        if (course != null) {
            sql += " AND course_ref = :course";
            params.put("course", course);
        }
        if (status != null && !status.isBlank()) {
            sql += " AND status = CAST(:status AS bet.event_status)";
            params.put("status", status);
        }
        if (search != null && !search.isBlank()) {
            sql += """
                 AND to_tsvector('pg_catalog.russian', bet.search_text(course_title || ' ' || description))
                     @@ plainto_tsquery('pg_catalog.russian', bet.search_text(:search))
                """;
            params.put("search", search);
        }
        return jdbc.queryForList(sql + " ORDER BY closes_at, id", params);
    }

    public Optional<Map<String, Object>> event(int id) {
        return jdbc.queryForList(EVENT + " WHERE id = :id", Map.of("id", id)).stream().findFirst();
    }

    public List<Map<String, Object>> market(int id) {
        return jdbc.queryForList("""
            SELECT code::text AS code, coefficient FROM bet.market WHERE event_id = :id ORDER BY code
            """, Map.of("id", id));
    }

    public List<Map<String, Object>> stakes(int accountId, Boolean active) {
        return jdbc.queryForList("""
            SELECT s.id, s.event_id, e.course_title, s.code::text AS code, s.amount,
                   s.fixed_coefficient, s.placed_at, s.status::text AS status, s.payout, e.cancel_reason, e.result_code::text
            FROM bet.stake s JOIN bet.forecast_event e ON e.id = s.event_id
            WHERE s.account_id = :account
            """ + (active == null ? "" : active ? " AND s.status = 'ACTIVE'" : " AND s.status <> 'ACTIVE'") + " ORDER BY s.placed_at DESC, s.id DESC",
            Map.of("account", accountId));
    }

    public List<Map<String, Object>> operations(int accountId) {
        return jdbc.queryForList("""
            SELECT id, stake_id, kind::text AS kind, amount, created_at FROM bet.point_operation
            WHERE account_id = :account ORDER BY created_at DESC, id DESC
            """, Map.of("account", accountId));
    }

    public List<Map<String, Object>> notifications(int accountId) {
        return jdbc.queryForList("""
            SELECT n.id, n.event_id, n.created_at, n.read_at, e.course_title,
                   e.status::text AS status, e.result_code::text AS result_code, e.cancel_reason
            FROM bet.notification n JOIN bet.forecast_event e ON e.id = n.event_id
            WHERE n.account_id = :account ORDER BY n.created_at DESC, n.id DESC
            """, Map.of("account", accountId));
    }

    public int markRead(int accountId, int id) {
        return jdbc.update("""
            UPDATE bet.notification SET read_at = COALESCE(read_at, greatest(clock_timestamp(), created_at))
            WHERE id = :id AND account_id = :account
            """, Map.of("id", id, "account", accountId));
    }

    public Map<String, Object> statistics(int accountId) {
        return jdbc.queryForMap("""
            SELECT count(*) AS total,
                   count(*) FILTER (WHERE status = 'ACTIVE') AS active,
                   count(*) FILTER (WHERE status = 'WON') AS won,
                   count(*) FILTER (WHERE status = 'LOST') AS lost,
                   count(*) FILTER (WHERE status = 'REFUNDED') AS refunded,
                   coalesce(sum(amount), 0) AS total_staked,
                   coalesce(sum(payout), 0) AS total_payout
            FROM bet.stake WHERE account_id = :account
            """, Map.of("account", accountId));
    }

    public List<Map<String, Object>> accounts() {
        return jdbc.queryForList("""
            SELECT id, login, student_ref, role::text AS role, balance
            FROM bet.account ORDER BY id
            """, Map.of());
    }

}
