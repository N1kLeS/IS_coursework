package ru.itmo.bet.config;

import java.util.Locale;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.ProviderManager;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import ru.itmo.bet.repository.AccountRepository;
import ru.itmo.common.RequestErrors;

@Configuration
public class SecurityConfig {
    @Bean
    BCryptPasswordEncoder passwords() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    AuthenticationManager authentication(AccountRepository accounts, BCryptPasswordEncoder encoder) {
        var provider = new DaoAuthenticationProvider(login -> {
            var a = accounts.findByLogin(login.strip().toLowerCase(Locale.ROOT))
                .orElseThrow(() -> new UsernameNotFoundException("Пользователь не найден."));
            return User.withUsername(a.getLogin()).password(a.getPasswordHash()).roles(a.getRole()).build();
        });
        provider.setPasswordEncoder(encoder);
        return new ProviderManager(provider);
    }

    @Bean
    HttpSessionSecurityContextRepository sessions() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http, HttpSessionSecurityContextRepository sessions) throws Exception {
        return http.securityContext(c -> c.securityContextRepository(sessions))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/csrf", "/api/register", "/api/login", "/error").permitAll()
                .requestMatchers("/api/admin/**").hasRole("ADMIN")
                .requestMatchers("/api/stakes").hasRole("STUDENT")
                .anyRequest().authenticated())
            .exceptionHandling(e -> e
                .authenticationEntryPoint((req, res, ex) -> RequestErrors.accessError(res, HttpStatus.UNAUTHORIZED))
                .accessDeniedHandler((req, res, ex) -> RequestErrors.accessError(res, HttpStatus.FORBIDDEN)))
            .logout(l -> l.logoutUrl("/api/logout")
                .logoutSuccessHandler((req, res, auth) -> res.setStatus(HttpStatus.NO_CONTENT.value())))
            .build();
    }
}
