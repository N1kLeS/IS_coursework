package ru.itmo.bet.service;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;
import ru.itmo.bet.dto.Event;
import ru.itmo.bet.repository.ForecastRepository;
import ru.itmo.common.Snapshot;

@Service
public class ForecastService {
    private final ForecastRepository forecasts;
    private final RestClient students;
    private static final String COURSE = "/students/{student}/courses/{course}";

    public ForecastService(ForecastRepository forecasts, RestClient students) {
        this.forecasts = forecasts;
        this.students = students;
    }

    @Transactional
    public int publish(int admin, int student, int course, String description, Instant open, Instant close) {
        forecasts.lockStudent(student);
        Snapshot s = snapshot(student, course, Instant.now());
        if (!s.publishable() || open.isBefore(s.startsAt()) || !open.isBefore(close)
            || close.isAfter(s.ppa2EndsAt())) throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Проверьте доступность дисциплины и даты приёма ставок.");
        int id = forecasts.publish(admin, student, course, description, s, open, close);
        Snapshot frozen = students.post().uri(COURSE + "/freeze", student, course).retrieve().body(Snapshot.class);
        if (frozen == null || !frozen.publishable() || !s.title().equals(frozen.title()))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Данные дисциплины изменились. Обновите страницу и повторите попытку.");
        return id;
    }

    @Transactional
    public void edit(int id, String description, Instant open, Instant close) {
        if ((description == null && open == null) || (description != null && description.isBlank())
            || (open == null) != (close == null) || (open != null && !open.isBefore(close)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                "Укажите описание или обе даты. Дата открытия должна быть раньше даты закрытия.");
        if (!forecasts.lockEvent(id)
            || (description != null && !forecasts.describe(id, description))
            || (open != null && !forecasts.changeWindow(id, open, close)))
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                "Прогноз не найден или его уже нельзя изменить.");
    }

    @Transactional
    public Map<String,Object> place(int account, int event, String code, BigDecimal amount, UUID request) {
        return forecasts.place(account, event, code, amount, request);
    }

    @Transactional
    public void cancel(int admin, int id, String reason) {
        forecasts.finish(id, null, reason.strip(), admin);
    }

    private Snapshot snapshot(int student, int course, Instant at) {
        return Objects.requireNonNull(students.get().uri(COURSE + "/snapshot?at={at}", student, course, at)
            .retrieve().body(Snapshot.class));
    }

    @Transactional
    public void closeDue() {
        forecasts.closeDue();
    }

    public List<Event> openEvents() {
        return forecasts.openEvents(null, null);
    }

    @Transactional
    public void reprice(Event event) {
        if (!forecasts.lockEvent(event.id())) return;
        Instant now = Instant.now();
        var initial = snapshot(event.student(), event.course(), event.createdAt());
        var current = snapshot(event.student(), event.course(), now);
        var odds = OddsCalculator.calculate(event.withCalendar(initial), event.createdAt(), event.withCalendar(current), now);
        forecasts.coefficients(event.id(), odds);
    }
}
