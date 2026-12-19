package ru.itmo.student.controller;

import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ru.itmo.common.Fact;
import ru.itmo.common.GenerationCandidate;
import ru.itmo.student.service.FactService;

@RestController
public class FactController {
    private final FactService facts;

    public FactController(FactService facts) {
        this.facts = facts;
    }

    @GetMapping("/generator/candidate")
    public ResponseEntity<GenerationCandidate> candidate() {
        return facts.candidate().map(ResponseEntity::ok)
            .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/facts/{id}")
    public Fact fact(@PathVariable UUID id) {
        return facts.fact(id);
    }

    @PostMapping("/facts")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public Fact ingest(@RequestBody Fact input) {
        return facts.ingest(input);
    }
}
