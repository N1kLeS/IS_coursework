package ru.itmo.student.controller;

import java.time.Instant;
import org.springframework.web.bind.annotation.*;
import ru.itmo.common.Snapshot;
import ru.itmo.student.service.SnapshotService;

@RestController
@RequestMapping("/students/{studentId}/courses/{courseId}")
public class SnapshotController {
    private final SnapshotService service;

    public SnapshotController(SnapshotService service) {
        this.service = service;
    }

    @GetMapping("/snapshot")
    public Snapshot snapshot(@PathVariable int studentId, @PathVariable int courseId,
                      @RequestParam(required = false) Instant at) {
        return service.snapshot(studentId, courseId, at);
    }

    @PostMapping("/freeze")
    public Snapshot freeze(@PathVariable int studentId, @PathVariable int courseId,
                    @RequestParam(required = false) Instant at) {
        return service.freeze(studentId, courseId, at);
    }
}
