package ru.itmo.student.exception;

import java.sql.SQLException;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import ru.itmo.common.RequestErrors;

@RestControllerAdvice
public class StudentErrors extends RequestErrors {
    @ExceptionHandler(DataAccessException.class)
    public ProblemDetail databaseError(DataAccessException error) {
        if (error.getMostSpecificCause() instanceof SQLException sql) {
            String state = sql.getSQLState();
            if ("23505".equals(state)) {
                return problem(HttpStatus.CONFLICT, "Такая запись об обучении уже существует.");
            }
            if (state != null && (state.startsWith("23") || state.startsWith("22") || state.startsWith("P0"))) {
                return problem(HttpStatus.BAD_REQUEST, databaseMessage(sql, "Проверьте учебные данные."));
            }
        }
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, "Не удалось выполнить операцию с учебными данными.");
    }
}
