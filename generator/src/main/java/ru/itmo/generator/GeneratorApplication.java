package ru.itmo.generator;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.ProblemDetail;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import ru.itmo.common.Fact;

public class GeneratorApplication {
    public static void main(String[] args) {
        try {
            send(args);
            return;
        } catch (NumberFormatException ex) {
            System.err.println("Проверьте номера студента, дисциплины, контрольной точки и количество баллов.");
        } catch (IllegalArgumentException | IllegalStateException ex) {
            System.err.println(ex.getMessage());
        } catch (RestClientResponseException ex) {
            var problem = ex.getResponseBodyAs(ProblemDetail.class);
            System.err.println(problem == null ? "Сервис отклонил запрос. Код HTTP " + ex.getStatusCode().value()
                : problem.getDetail());
        } catch (RestClientException ex) {
            System.err.println("Не удалось получить ответ от сервиса учебных данных.");
        }
        System.exit(1);
    }

    private static void send(String[] args) {
        String baseUrl = System.getenv().getOrDefault("STUDENT_URL", "http://127.0.0.1:8081");
        String password = System.getenv("GENERATOR_PASSWORD");
        if (password == null || password.isBlank()) throw new IllegalStateException("Задайте переменную окружения GENERATOR_PASSWORD.");
        Fact sample = generate(args);
        Fact received = RestClient.create(baseUrl).post().uri("/facts")
            .headers(headers -> headers.setBasicAuth("generator", password))
            .body(sample).retrieve().body(Fact.class);
        if (received == null) throw new IllegalStateException("Сервис не подтвердил получение события.");
        System.out.printf("Учебное событие принято. Студент №%d, тип %s, идентификатор %s%n",
            received.studentId(), received.kind(), received.id());
    }

    static Fact generate(String[] args) {
        if (args.length < 3) throw new IllegalArgumentException("Укажите тип события, номер студента и номер дисциплины или статус.");
        String kind = args[0];
        int student = Integer.parseInt(args[1]);
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();
        if (kind.equals("STATUS") && args.length == 5)
            return new Fact(id, student, null, kind, now, null, null, null, args[2], args[4], flag(args[3]));
        int course = Integer.parseInt(args[2]);
        if (kind.equals("POINT") && args.length == 6)
            return new Fact(id, student, course, kind, now, Integer.valueOf(args[3]),
                new BigDecimal(args[4]), flag(args[5]), null, null, false);
        if (args.length == 3 && java.util.Set.of("PASS", "DISMISSAL", "RESTRUCTURING").contains(kind))
            return new Fact(id, student, course, kind, now, null, null, null, null, null, false);
        throw new IllegalArgumentException("Проверьте тип события и количество аргументов.");
    }

    private static boolean flag(String value) {
        return switch (value) {
            case "true" -> true;
            case "false" -> false;
            default -> throw new IllegalArgumentException("Укажите true или false.");
        };
    }
}
