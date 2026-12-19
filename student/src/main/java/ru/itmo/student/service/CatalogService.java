package ru.itmo.student.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import ru.itmo.student.dto.Checkpoint;
import ru.itmo.student.dto.CourseCreate;
import ru.itmo.student.dto.CourseEdit;
import ru.itmo.student.dto.DirectoryRecord;
import ru.itmo.student.entity.StudentEntry;
import ru.itmo.student.repository.AcademicRepository;
import ru.itmo.student.repository.StudentDirectory;
import tools.jackson.databind.ObjectMapper;

@Service
public class CatalogService {
    private final ObjectMapper json;
    private final StudentDirectory directory;
    private final AcademicRepository academic;

    public CatalogService(ObjectMapper json, StudentDirectory directory, AcademicRepository academic) {
        this.json = json;
        this.directory = directory;
        this.academic = academic;
    }

    public List<DirectoryRecord> students() {
        return directory.findAllByOrderByIdAsc().stream().map(StudentEntry::details).toList();
    }

    public DirectoryRecord student(int id) {
        return directory.findById(id).map(StudentEntry::details)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Студент не найден."));
    }

    public List<Map<String, Object>> groups() {
        return academic.groups();
    }

    public List<Map<String, Object>> terms() {
        return academic.terms();
    }

    public List<Map<String, Object>> courses() {
        return academic.courses();
    }

    public List<Map<String, Object>> studentCourses(int studentId) {
        return academic.studentCourses(studentId);
    }

    public Map<String, Object> course(int id) {
        var course = academic.findCourse(id).orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Дисциплина не найдена."));
        course.put("groupIds", academic.groupIds(id));
        course.put("checkpoints", checkpoints(id));
        return course;
    }

    public List<Map<String, Object>> checkpoints(int id) {
        return academic.checkpoints(id);
    }

    @Transactional
    public Map<String, Object> create(CourseCreate input) {
        if (input.termId() == null || input.groupIds() == null || input.groupIds().isEmpty()
            || input.groupIds().stream().anyMatch(Objects::isNull)
            || input.checkpoints() == null || input.checkpoints().isEmpty()
            || input.checkpoints().stream().anyMatch(Objects::isNull)) {
            throw invalid();
        }
        validateCourse(input.title(), input.passPoints());
        var points = input.checkpoints().stream().map(point -> {
            validateCheckpoint(point);
            return Map.of("code", point.code(), "title", point.title(), "point_type", point.pointType(),
                "max_points", point.maxPoints(), "due_at", point.dueAt().toString(), "mandatory", point.mandatory());
        }).toList();
        var id = academic.createCourse(input.termId(), input.title(), input.passPoints(),
            input.groupIds(), json.writeValueAsString(points));
        return course(Objects.requireNonNull(id));
    }

    @Transactional
    public Map<String, Object> edit(int id, CourseEdit input) {
        validateCourse(input.title(), input.passPoints());
        int changed = academic.edit(id, input.title(), input.passPoints());
        if (changed == 0) {
            course(id);
            throw new ResponseStatusException(HttpStatus.CONFLICT, "После публикации прогноза нельзя менять структуру дисциплины.");
        }
        attainable(id);
        return course(id);
    }

    @Transactional
    public Map<String, Object> createCheckpoint(int id, Checkpoint point) {
        validateCheckpoint(point);
        course(id);
        int pointId = academic.addPoint(id, point);
        return academic.point(id, pointId);
    }

    @Transactional
    public Map<String, Object> editCheckpoint(int id, int checkpointId,
                                       Checkpoint point) {
        validateCheckpoint(point);
        requireCheckpoint(academic.editPoint(id, checkpointId, point));
        BigDecimal awarded = academic.awarded(id, checkpointId);
        if (awarded != null && awarded.compareTo(point.maxPoints()) > 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Максимум за контрольную точку не может быть меньше уже начисленных баллов.");
        }
        attainable(id);
        return academic.point(id, checkpointId);
    }

    @Transactional
    public void deleteCheckpoint(int id, int checkpointId) {
        requireCheckpoint(academic.deletePoint(id, checkpointId));
        attainable(id);
    }

    private void attainable(int id) {
        Boolean attainable = academic.attainable(id);
        if (!Boolean.TRUE.equals(attainable)) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Проходной балл превышает сумму баллов за все контрольные точки.");
        }
    }

    private static void requireCheckpoint(int changed) {
        if (changed == 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Контрольная точка не найдена.");
        }
    }

    private static void validateCourse(String title, BigDecimal passPoints) {
        if (blank(title) || !positivePoints(passPoints)) {
            throw invalid();
        }
    }

    private static void validateCheckpoint(Checkpoint point) {
        if (blank(point.code()) || blank(point.title()) || blank(point.pointType())
            || !positivePoints(point.maxPoints()) || point.dueAt() == null || point.mandatory() == null) {
            throw invalid();
        }
    }

    private static boolean positivePoints(BigDecimal points) {
        return points != null && points.signum() > 0 && points.stripTrailingZeros().scale() <= 2;
    }

    private static boolean blank(String text) {
        return text == null || text.isBlank();
    }

    private static ResponseStatusException invalid() {
        return new ResponseStatusException(HttpStatus.BAD_REQUEST, "Проверьте данные дисциплины и контрольных точек.");
    }
}
