package ru.itmo.student.kafka;

import java.util.concurrent.TimeUnit;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import ru.itmo.common.Fact;
import ru.itmo.student.service.FactService;
import tools.jackson.databind.ObjectMapper;

@Component
public class FactPublisher {
    private final FactService facts;
    private final KafkaTemplate<String, String> kafka;
    private final ObjectMapper json;

    public FactPublisher(FactService facts, KafkaTemplate<String, String> kafka, ObjectMapper json) {
        this.facts = facts;
        this.kafka = kafka;
        this.json = json;
    }

    @Scheduled(fixedDelayString = "${itmo.outbox-delay-ms:1000}")
    public void publish() {
        facts.publishPending(this::send);
    }

    private void send(Fact fact) {
        try {
            kafka.send("study-facts", Integer.toString(fact.studentId()), json.writeValueAsString(fact))
                .get(5, TimeUnit.SECONDS);
        } catch (Exception ex) {
            if (ex instanceof InterruptedException) Thread.currentThread().interrupt();
            throw new IllegalStateException("Не удалось отправить в Kafka учебное событие " + fact.id(), ex);
        }
    }
}
