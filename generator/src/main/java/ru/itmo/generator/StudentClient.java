package ru.itmo.generator;

import java.time.Duration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import ru.itmo.common.Fact;
import ru.itmo.common.GenerationCandidate;

final class StudentClient {
    private final RestClient client;

    StudentClient(String url, String password) {
        var http = java.net.http.HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(Duration.ofSeconds(5));
        client = RestClient.builder().baseUrl(url).requestFactory(factory)
            .defaultHeaders(headers -> headers.setBasicAuth("generator", password)).build();
    }

    GenerationCandidate candidate() {
        return client.get().uri("/generator/candidate").retrieve().body(GenerationCandidate.class);
    }

    void send(Fact fact) {
        Fact saved = client.post().uri("/facts").body(fact).retrieve().body(Fact.class);
        if (saved == null || !fact.id().equals(saved.id())) {
            throw new IllegalStateException("Сервис не подтвердил получение события.");
        }
        System.out.printf("Студент №%d, событие %s, UUID %s", saved.studentId(), saved.kind(), saved.id());
        if (saved.courseId() != null) System.out.printf(", дисциплина №%d", saved.courseId());
        if (saved.checkpointId() != null) {
            System.out.printf(", точка №%d, баллы %s, зачёт %s", saved.checkpointId(),
                saved.points(), Boolean.TRUE.equals(saved.credited()) ? "да" : "нет");
        }
        System.out.println();
    }
}
