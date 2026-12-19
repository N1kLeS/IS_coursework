package ru.itmo.bet.service;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.itmo.bet.repository.ForecastRepository;
import ru.itmo.common.Fact;
import tools.jackson.databind.ObjectMapper;

@Service
public class FactProcessor {
    private final ForecastRepository forecasts;
    private final ForecastService service;
    private final ObjectMapper json;

    public FactProcessor(ForecastRepository forecasts, ForecastService service, ObjectMapper json) {
        this.forecasts = forecasts;
        this.service = service;
        this.json = json;
    }

    @Transactional
    public void apply(Fact fact) {
        forecasts.lockStudent(fact.studentId());
        var payload = (tools.jackson.databind.node.ObjectNode) json.valueToTree(fact);
        if (fact.newStatus() != null)
            payload.put("new_status", fact.newStatus());
        payload.remove("newStatus");
        if (!forecasts.store(fact, payload.toString())) return;
        if ("POINT".equals(fact.kind())) {
            for (var event : forecasts.openEvents(fact.studentId(), fact.courseId()))
                service.reprice(event);
            return;
        }
        if ("STATUS".equals(fact.kind()) && !fact.invalidates()) return;
        for (int id : forecasts.affected(fact)) {
            if (forecasts.lockEvent(id))
                forecasts.finish(id, fact.id(), fact.invalidates() ? fact.reason() : null, null);
        }
    }
}
