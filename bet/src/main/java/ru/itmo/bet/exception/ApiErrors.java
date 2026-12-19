package ru.itmo.bet.exception;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.*;
import ru.itmo.common.RequestErrors;

@RestControllerAdvice
public class ApiErrors extends RequestErrors {
    private static final Logger log = LoggerFactory.getLogger(ApiErrors.class);

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail unauthorized() {
        return problem(HttpStatus.UNAUTHORIZED, "Неверный логин или пароль.");
    }

    @ExceptionHandler(DataAccessException.class)
    public ProblemDetail database(DataAccessException ex) {
        var cause = ex.getMostSpecificCause();
        if (cause instanceof java.sql.SQLException sql && sql.getSQLState() != null
            && sql.getSQLState().matches("22...|23...|P0...")) {
            String message = "23505".equals(sql.getSQLState())
                ? "Запись с такими данными уже существует." : "Проверьте данные и условия операции.";
            return problem(HttpStatus.CONFLICT, databaseMessage(sql, message));
        }
        log.warn("Ошибка при обращении к базе прогнозов", ex);
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "База прогнозов временно недоступна.");
    }

    @ExceptionHandler(RestClientException.class)
    public ProblemDetail student(RestClientException ex) {
        if (ex instanceof HttpClientErrorException bad
            && !bad.getStatusCode().isSameCodeAs(HttpStatus.UNAUTHORIZED)
            && !bad.getStatusCode().isSameCodeAs(HttpStatus.FORBIDDEN)) {
            var error = bad.getResponseBodyAs(ProblemDetail.class);
            return problem(bad.getStatusCode(), error == null || error.getDetail() == null
                ? "Сервис учебных данных отклонил запрос." : error.getDetail());
        }
        log.warn("Ошибка обращения к сервису учебных данных. Причина {}", ex.getClass().getSimpleName());
        return problem(HttpStatus.SERVICE_UNAVAILABLE, "Сервис учебных данных временно недоступен.");
    }
}
