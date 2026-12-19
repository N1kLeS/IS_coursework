package ru.itmo.bet.controller;

import org.springframework.http.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.JsonNode;

@RestController
@RequestMapping("/api/admin")
public class AcademicController {
    private final RestClient students;

    public AcademicController(RestClient students) {
        this.students = students;
    }

    @GetMapping("/{catalog:students|groups|terms|courses}")
    public JsonNode catalog(@PathVariable String catalog) {
        return students.get().uri("/{catalog}", catalog).retrieve().body(JsonNode.class);
    }

    @GetMapping("/students/{id}/courses")
    public JsonNode assigned(@PathVariable int id) {
        return students.get().uri("/students/{id}/courses", id).retrieve().body(JsonNode.class);
    }

    @GetMapping("/courses/{id}")
    public JsonNode course(@PathVariable int id) {
        return students.get().uri("/courses/{id}", id).retrieve().body(JsonNode.class);
    }

    @PostMapping("/courses")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonNode create(@RequestBody JsonNode course) {
        return students.post().uri("/courses").body(course).retrieve().body(JsonNode.class);
    }

    @PatchMapping("/courses/{id}")
    public JsonNode edit(@PathVariable int id, @RequestBody JsonNode course) {
        return students.patch().uri("/courses/{id}", id).body(course).retrieve().body(JsonNode.class);
    }

    @PostMapping("/courses/{id}/checkpoints")
    @ResponseStatus(HttpStatus.CREATED)
    public JsonNode add(@PathVariable int id, @RequestBody JsonNode point) {
        return students.post().uri("/courses/{id}/checkpoints", id).body(point).retrieve().body(JsonNode.class);
    }

    @PutMapping("/courses/{id}/checkpoints/{point}")
    public JsonNode update(@PathVariable int id, @PathVariable int point, @RequestBody JsonNode input) {
        return students.put().uri("/courses/{id}/checkpoints/{point}", id, point)
            .body(input).retrieve().body(JsonNode.class);
    }

    @DeleteMapping("/courses/{id}/checkpoints/{point}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable int id, @PathVariable int point) {
        students.delete().uri("/courses/{id}/checkpoints/{point}", id, point).retrieve().toBodilessEntity();
    }
}
