package ru.itmo.bet.repository;

import java.math.BigDecimal;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class RegistrationRepository {
    private final JdbcTemplate db;

    public RegistrationRepository(JdbcTemplate db) {
        this.db = db;
    }

    public int createAccount(String login, String hash, int studentId) {
        return db.queryForObject("""
            INSERT INTO bet.account(login, password_hash, student_ref) VALUES (?, ?, ?) RETURNING id
            """, Integer.class, login, hash, studentId);
    }

    public void creditInitialBalance(int accountId, BigDecimal amount) {
        db.update("INSERT INTO bet.point_operation(account_id, kind, amount) VALUES (?, 'INITIAL', ?)", accountId, amount);
    }
}
