package ru.itmo.bet.controller;

import java.security.Principal;
import java.util.Map;
import org.springframework.web.bind.annotation.*;
import ru.itmo.bet.entity.Account;
import ru.itmo.bet.service.BetQueryService;

@RestController
@RequestMapping("/api")
public class BetQueryController {
    private final BetQueryService service;

    public BetQueryController(BetQueryService service) {
        this.service = service;
    }

    @GetMapping("/events")
    public Object events(@RequestParam(required = false) Integer course,
                         @RequestParam(required = false) String status,
                         @RequestParam(required = false) String search) {
        return service.events(course, status, search);
    }

    @GetMapping("/events/{id}")
    public Object event(@PathVariable int id) {
        return service.event(id);
    }

    @GetMapping("/me")
    public Object me(Principal principal) {
        Account a = service.account(principal.getName());
        var result = new java.util.LinkedHashMap<String, Object>();
        result.put("id", a.getId());
        result.put("login", a.getLogin());
        result.put("role", a.getRole());
        result.put("studentRef", a.getStudentRef());
        result.put("balance", a.getBalance());
        return result;
    }

    @GetMapping("/me/stakes")
    public Object stakes(Principal principal, @RequestParam(required = false) Boolean active) {
        return service.stakes(principal.getName(), active);
    }

    @GetMapping("/me/operations")
    public Object operations(Principal principal) {
        return service.operations(principal.getName());
    }

    @GetMapping("/me/notifications")
    public Object notifications(Principal principal) {
        return service.notifications(principal.getName());
    }

    @PatchMapping("/me/notifications/{id}")
    public Map<String, Boolean> markRead(Principal principal, @PathVariable int id) {
        service.markRead(principal.getName(), id);
        return Map.of("read", true);
    }
    @GetMapping("/me/statistics")
    public Object statistics(Principal principal) {
        return service.statistics(principal.getName());
    }

    @GetMapping("/admin/accounts")
    public Object accounts() {
        return service.accounts();
    }

    @GetMapping("/admin/accounts/{id}/stakes")
    public Object accountStakes(@PathVariable int id) {
        return service.accountStakes(id);
    }
}
