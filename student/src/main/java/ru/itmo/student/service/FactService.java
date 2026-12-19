package ru.itmo.student.service;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Consumer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.itmo.common.Fact;
import ru.itmo.common.GenerationCandidate;
import ru.itmo.student.repository.FactRepository;

@Service
public class FactService {
    private final FactRepository facts;

    public FactService(FactRepository facts) {
        this.facts = facts;
    }

    public Optional<GenerationCandidate> candidate() {
        return facts.candidate();
    }

    public Fact fact(UUID id) {
        return facts.findById(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Учебное событие не найдено."));
    }

    @Transactional
    public Fact ingest(Fact input) {
        if (input.id() == null || input.studentId() <= 0 || input.kind() == null
            || input.occurredAt() == null || input.occurredAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Проверьте данные учебного события.");
        }
        int inserted = facts.insert(input);
        Fact saved = fact(input.id());
        if (inserted == 0 && !sameFact(input, saved)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Этот идентификатор уже используется для другого учебного события.");
        }
        return saved;
    }

    private boolean sameFact(Fact input, Fact saved) {
        var timeDifference = java.time.Duration.between(input.occurredAt(), saved.occurredAt()).abs();
        return timeDifference.compareTo(java.time.Duration.ofNanos(1000)) < 0
            && new Fact(input.id(), input.studentId(), input.courseId(), input.kind(), saved.occurredAt(),
                input.checkpointId(), input.points() == null ? null : input.points().stripTrailingZeros(),
                input.credited(), input.newStatus(), input.reason(), input.invalidates())
                .equals(new Fact(saved.id(), saved.studentId(), saved.courseId(), saved.kind(), saved.occurredAt(),
                    saved.checkpointId(), saved.points() == null ? null : saved.points().stripTrailingZeros(),
                    saved.credited(), saved.newStatus(), saved.reason(), saved.invalidates()));
    }

    @Transactional(timeout = 30)
    public void publishPending(Consumer<Fact> send) {
        if (!facts.tryLockPublisher()) return;
        for (Fact fact : facts.unpublished()) {
            send.accept(fact);
            facts.markPublished(fact.id());
        }
    }
}
