package ru.itmo.student.controller;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import ru.itmo.student.dto.Checkpoint;
import ru.itmo.student.dto.CourseCreate;
import ru.itmo.student.dto.CourseEdit;
import ru.itmo.student.dto.DirectoryRecord;
import ru.itmo.student.service.CatalogService;

@RestController
public class CatalogController {
    private final CatalogService catalog;

    public CatalogController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @GetMapping("/students")
    public List<DirectoryRecord> students() {
        return catalog.students();
    }

    @GetMapping("/students/{id}")
    public DirectoryRecord student(@PathVariable int id) {
        return catalog.student(id);
    }

    @GetMapping("/groups")
    public List<Map<String, Object>> groups() {
        return catalog.groups();
    }

    @GetMapping("/terms")
    public List<Map<String, Object>> terms() {
        return catalog.terms();
    }

    @GetMapping("/courses")
    public List<Map<String, Object>> courses() {
        return catalog.courses();
    }

    @GetMapping("/students/{studentId}/courses")
    public List<Map<String, Object>> studentCourses(@PathVariable int studentId) {
        return catalog.studentCourses(studentId);
    }

    @GetMapping("/courses/{id}")
    public Map<String, Object> course(@PathVariable int id) {
        return catalog.course(id);
    }

    @GetMapping("/courses/{id}/checkpoints")
    public List<Map<String, Object>> checkpoints(@PathVariable int id) {
        return catalog.checkpoints(id);
    }

    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody CourseCreate input) {
        return catalog.create(input);
    }

    @PatchMapping("/courses/{id}")
    public Map<String, Object> edit(@PathVariable int id, @RequestBody CourseEdit input) {
        return catalog.edit(id, input);
    }

    @PostMapping("/courses/{id}/checkpoints")
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> createCheckpoint(@PathVariable int id, @RequestBody Checkpoint point) {
        return catalog.createCheckpoint(id, point);
    }

    @PutMapping("/courses/{id}/checkpoints/{checkpointId}")
    public Map<String, Object> editCheckpoint(@PathVariable int id, @PathVariable int checkpointId,
                                       @RequestBody Checkpoint point) {
        return catalog.editCheckpoint(id, checkpointId, point);
    }

    @DeleteMapping("/courses/{id}/checkpoints/{checkpointId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCheckpoint(@PathVariable int id, @PathVariable int checkpointId) {
        catalog.deleteCheckpoint(id, checkpointId);
    }
}
