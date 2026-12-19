package ru.itmo.student.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;
import ru.itmo.common.RequestErrors;

@Configuration
public class SecurityConfig {
    @Bean
    InMemoryUserDetailsManager users(@Value("${itmo.backend-password}") String backend,
                                     @Value("${itmo.generator-password}") String generator) {
        return new InMemoryUserDetailsManager(
            User.withUsername("backend").password("{noop}" + backend).roles("BACKEND").build(),
            User.withUsername("generator").password("{noop}" + generator).roles("GENERATOR").build()
        );
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http
            .csrf(csrf -> csrf.disable())
            .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(requests -> requests
                .dispatcherTypeMatchers(jakarta.servlet.DispatcherType.ERROR).permitAll()
                .requestMatchers(HttpMethod.GET, "/generator/candidate").hasRole("GENERATOR")
                .requestMatchers(HttpMethod.POST, "/facts").hasRole("GENERATOR")
                .anyRequest().hasRole("BACKEND"))
            .httpBasic(b -> b.authenticationEntryPoint((req, res, ex) -> {
                res.setHeader("WWW-Authenticate", "Basic realm=\"student\"");
                RequestErrors.accessError(res, HttpStatus.UNAUTHORIZED);
            }))
            .exceptionHandling(e -> e.accessDeniedHandler((req, res, ex) -> RequestErrors.accessError(res, HttpStatus.FORBIDDEN)))
            .build();
    }
}
