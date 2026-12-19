package ru.itmo.bet.service;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import ru.itmo.bet.dto.Student;
import ru.itmo.bet.repository.RegistrationRepository;

@Service
public class RegistrationService {
    private final RestClient students;
    private final BCryptPasswordEncoder encoder;
    private final TransactionTemplate transactions;
    private final RegistrationRepository registrations;
    private final BigDecimal initial;

    public RegistrationService(RestClient students, BCryptPasswordEncoder encoder, TransactionTemplate transactions,
                        RegistrationRepository registrations, @Value("${itmo.initial-balance}") BigDecimal initial) {
        this.students = students;
        this.encoder = encoder;
        this.transactions = transactions;
        this.registrations = registrations;
        this.initial = initial;
    }

    public void register(String login, String password, int studentId) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Пароль должен занимать не больше 72 байт в кодировке UTF-8.");
        var student = students.get().uri("/students/{id}", studentId).retrieve().body(Student.class);
        if (student == null || student.id() != studentId || !"ACTIVE".equals(student.status()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Регистрация доступна только действующим студентам.");
        String hash = encoder.encode(password);
        transactions.executeWithoutResult(tx -> {
            int id = registrations.createAccount(login.strip().toLowerCase(Locale.ROOT), hash, studentId);
            registrations.creditInitialBalance(id, initial);
        });
    }
}
