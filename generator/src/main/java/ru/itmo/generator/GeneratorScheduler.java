package ru.itmo.generator;

import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

final class GeneratorScheduler {
    private final StudentClient students;

    GeneratorScheduler(StudentClient students) {
        this.students = students;
    }

    void run(int seconds) throws InterruptedException {
        System.out.printf("Автоматический режим. Интервал %d с.%n", seconds);
        while (!Thread.currentThread().isInterrupted()) {
            try {
                var candidate = students.candidate();
                if (candidate == null) {
                    System.out.println("Сейчас нет подходящих дисциплин. Ожидаю следующей проверки.");
                } else {
                    students.send(FactGenerator.next(candidate));
                }
            } catch (RestClientResponseException ex) {
                if (ex.getStatusCode().is4xxClientError()
                    && !ex.getStatusCode().isSameCodeAs(HttpStatus.CONFLICT)) {
                    throw ex;
                }
                System.err.printf("Сервис вернул HTTP %d. Повторю выбор на следующем шаге.%n", ex.getStatusCode().value());
            } catch (RestClientException ex) {
                System.err.println("Сервис учебных данных недоступен. Повторю запрос на следующем шаге.");
            }
            TimeUnit.SECONDS.sleep(seconds);
        }
    }
}
