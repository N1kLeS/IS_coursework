package ru.itmo.bet.controller;

import jakarta.validation.Valid;
import java.security.Principal;
import java.util.*;
import org.springframework.web.bind.annotation.*;
import ru.itmo.bet.dto.Cancel;
import ru.itmo.bet.dto.Edit;
import ru.itmo.bet.dto.Publish;
import ru.itmo.bet.dto.Stake;
import ru.itmo.bet.service.BetQueryService;
import ru.itmo.bet.service.ForecastService;

@RestController
@RequestMapping("/api")
public class ForecastController {
    private final ForecastService service;
    private final BetQueryService users;

    public ForecastController(ForecastService service, BetQueryService users) {
        this.service = service;
        this.users = users;
    }

    @PostMapping("/admin/events")
    public Map<String,Integer> publish(Principal principal, @Valid @RequestBody Publish input) {
        int id = service.publish(users.account(principal.getName()).getId(), input.studentId(), input.courseId(),
            input.description(), input.opensAt(), input.closesAt());
        return Map.of("id", id);
    }

    @PatchMapping("/admin/events/{id}")
    public void edit(@PathVariable int id, @RequestBody Edit input) {
        service.edit(id, input.description(), input.opensAt(), input.closesAt());
    }

    @PostMapping("/admin/events/{id}/cancel")
    public void cancel(Principal principal, @PathVariable int id, @Valid @RequestBody Cancel input) {
        service.cancel(users.account(principal.getName()).getId(), id, input.reason());
    }

    @PostMapping("/stakes")
    public Map<String,Object> place(Principal principal, @Valid @RequestBody Stake input) {
        return service.place(users.account(principal.getName()).getId(), input.eventId(), input.code(),
            input.amount(), input.requestId());
    }
}
