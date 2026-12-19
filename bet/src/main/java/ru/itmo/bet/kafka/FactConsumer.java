package ru.itmo.bet.kafka;

import org.slf4j.*;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;
import org.springframework.web.client.*;
import ru.itmo.bet.service.FactProcessor;
import ru.itmo.common.Fact;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

@Component
public class FactConsumer {
    private static final Logger log = LoggerFactory.getLogger(FactConsumer.class);
    private final ObjectMapper json;
    private final RestClient students;
    private final FactProcessor processor;

    public FactConsumer(ObjectMapper json, RestClient students, FactProcessor processor) {
        this.json = json;
        this.students = students;
        this.processor = processor;
    }

    @KafkaListener(topics = "study-facts")
    public void receive(String message) {
        Fact f;
        try {
            f = json.readValue(message, Fact.class);
        } catch (JacksonException ex) {
            log.warn("Некорректный JSON в топике study-facts. Ошибка {}", ex.getClass().getSimpleName());
            return;
        }
        if (f == null || f.id() == null) {
            log.warn("В сообщении нет идентификатора учебного события.");
            return;
        }
        try {
            Fact saved;
            try {
                saved = students.get().uri("/facts/{id}", f.id()).retrieve().body(Fact.class);
            } catch (HttpClientErrorException.NotFound ex) {
                log.warn("Учебное событие {} не найдено.", f.id());
                return;
            }
            if (!f.equals(saved)) {
                log.warn("Сервис не подтвердил учебное событие {}.", f.id());
                return;
            }
            processor.apply(f);
        } catch (RuntimeException ex) {
            log.error("Не удалось обработать учебное событие {}.", f.id(), ex);
            throw ex;
        }
    }
}
