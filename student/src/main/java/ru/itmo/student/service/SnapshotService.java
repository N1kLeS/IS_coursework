package ru.itmo.student.service;

import java.time.Instant;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.itmo.common.Snapshot;
import ru.itmo.student.repository.AcademicRepository;

@Service
public class SnapshotService {
    private final AcademicRepository academic;

    public SnapshotService(AcademicRepository academic) {
        this.academic = academic;
    }

    public Snapshot snapshot(int studentId, int courseId, Instant at) {
        Instant effectiveAt = at == null ? Instant.now() : at;
        var snapshots = academic.snapshot(studentId, courseId, effectiveAt);
        if (snapshots.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "У студента нет такой дисциплины.");
        }
        return snapshots.get(0);
    }

    @Transactional
    public Snapshot freeze(int studentId, int courseId, Instant at) {
        academic.freeze(studentId, courseId);
        Snapshot snapshot = snapshot(studentId, courseId, at);
        if (!snapshot.publishable() || !academic.isFrozen(courseId)) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Для этого студента нельзя опубликовать прогноз по выбранной дисциплине.");
        }
        return snapshot;
    }
}
