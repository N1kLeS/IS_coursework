package ru.itmo.bet.scheduler;

import org.slf4j.*;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.itmo.bet.service.ForecastService;

@Component
public class EventScheduler {
    private static final Logger log = LoggerFactory.getLogger(EventScheduler.class);
    private final ForecastService service;

    public EventScheduler(ForecastService service) {
        this.service = service;
    }

    @Scheduled(fixedDelay = 5000)
    public void close() {
        service.closeDue();
    }

    @Scheduled(fixedDelayString = "${itmo.refresh-ms:60000}")
    public void refresh() {
        for (var event : service.openEvents()) {
            try {
                service.reprice(event);
            } catch (RuntimeException ex) {
                log.error("Не удалось пересчитать коэффициенты прогноза {}.", event.id(), ex);
            }
        }
    }
}
