package ru.itmo.bet.config;

import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.util.backoff.FixedBackOff;
import org.springframework.web.client.RestClient;

@Configuration
public class IntegrationConfig {
    @Bean
    RestClient studentClient(@Value("${itmo.student-url}") String url,
                             @Value("${itmo.backend-password}") String password) {
        var factory = new JdkClientHttpRequestFactory(java.net.http.HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2)).build());
        factory.setReadTimeout(Duration.ofSeconds(4));
        return RestClient.builder().baseUrl(url).requestFactory(factory)
            .defaultHeaders(h -> h.setBasicAuth("backend", password)).build();
    }

    @Bean
    DefaultErrorHandler kafkaErrors() {
        return new DefaultErrorHandler(new FixedBackOff(2000, FixedBackOff.UNLIMITED_ATTEMPTS));
    }
}
