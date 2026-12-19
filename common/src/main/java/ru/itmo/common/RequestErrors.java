package ru.itmo.common;

import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.postgresql.util.PSQLException;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;

public abstract class RequestErrors {
    protected static ProblemDetail problem(HttpStatusCode status, String message) {
        var result = ProblemDetail.forStatusAndDetail(status, message);
        result.setTitle(title(status));
        return result;
    }

    private static String title(HttpStatusCode status) {
        if (!(status instanceof HttpStatus known)) return "Ошибка обработки запроса";
        return switch (known) {
            case BAD_REQUEST -> "Некорректный запрос";
            case UNAUTHORIZED -> "Ошибка входа";
            case FORBIDDEN -> "Доступ запрещён";
            case NOT_FOUND -> "Данные не найдены";
            case CONFLICT -> "Конфликт данных";
            case SERVICE_UNAVAILABLE -> "Сервис недоступен";
            default -> "Ошибка обработки запроса";
        };
    }

    public static void accessError(HttpServletResponse response, HttpStatus status) throws IOException {
        response.setStatus(status.value());
        response.setContentType("application/problem+json");
        response.setCharacterEncoding("UTF-8");
        String detail = status == HttpStatus.UNAUTHORIZED ? "Требуется авторизация." : "Недостаточно прав или неверный токен CSRF.";
        response.getWriter().write("{\"status\":" + status.value() + ",\"detail\":\"" + detail + "\"}");
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ProblemDetail rejected(ResponseStatusException ex) {
        return problem(ex.getStatusCode(), ex.getReason());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ProblemDetail validation(MethodArgumentNotValidException ex) {
        var field = ex.getBindingResult().getFieldError();
        return problem(HttpStatus.BAD_REQUEST, field == null ? "Проверьте введённые данные." : field.getDefaultMessage());
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
        MissingServletRequestParameterException.class})
    public ProblemDetail malformed() {
        return problem(HttpStatus.BAD_REQUEST, "Проверьте формат запроса, обязательные параметры и типы значений.");
    }

    protected static String databaseMessage(Throwable cause, String fallback) {
        if (cause instanceof PSQLException pg && "P0001".equals(pg.getSQLState())) {
            var error = pg.getServerErrorMessage();
            if (error != null && error.getMessage() != null) return error.getMessage();
        }
        return fallback;
    }
}
