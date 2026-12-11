package ru.spasalon.exception;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.context.request.WebRequest;
import java.util.Map;

@RestControllerAdvice
public class ApiErrors extends ResponseEntityExceptionHandler {
    public static ResponseStatusExceptionFactory errors() {
        return new ResponseStatusExceptionFactory();
    }

    public static final class ResponseStatusExceptionFactory {
        public org.springframework.web.server.ResponseStatusException missing(String message) {
            return new org.springframework.web.server.ResponseStatusException(HttpStatus.NOT_FOUND, message);
        }

        public org.springframework.web.server.ResponseStatusException invalid(String message) {
            return new org.springframework.web.server.ResponseStatusException(HttpStatus.BAD_REQUEST, message);
        }

        public org.springframework.web.server.ResponseStatusException conflict(String message) {
            return new org.springframework.web.server.ResponseStatusException(HttpStatus.CONFLICT, message);
        }
    }

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException error,
            HttpHeaders headers, HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest().body(Map.of("detail", "Проверьте обязательные поля, длину текста и диапазоны чисел."));
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    ResponseEntity<Map<String, String>> constraint() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("detail", "Не удалось сохранить данные. Проверьте уникальность и допустимость значений."));
    }
}
