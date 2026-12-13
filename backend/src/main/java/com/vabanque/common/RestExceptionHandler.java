package com.vabanque.common;

import com.vabanque.board.BoardValidationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

import java.util.List;

/** REST errors as {@code {code, message, errors}} with a matching HTTP status. */
@RestControllerAdvice
public class RestExceptionHandler {

    public record ApiError(ErrorCode code, String message, List<String> errors) {
    }

    @ExceptionHandler(BoardValidationException.class)
    public ResponseEntity<ApiError> validation(BoardValidationException e) {
        return ResponseEntity.badRequest().body(new ApiError(e.code(), e.getMessage(), e.errors()));
    }

    @ExceptionHandler(GameException.class)
    public ResponseEntity<ApiError> game(GameException e) {
        HttpStatus status = switch (e.code()) {
            case ROOM_NOT_FOUND, BOARD_NOT_FOUND, CATEGORY_NOT_FOUND -> HttpStatus.NOT_FOUND;
            case CONFLICT, USERNAME_TAKEN -> HttpStatus.CONFLICT;
            case NOT_AUTHENTICATED, INVALID_CREDENTIALS -> HttpStatus.UNAUTHORIZED;
            case FORBIDDEN, NOT_OWNER, INVALID_REGISTRATION_CODE -> HttpStatus.FORBIDDEN;
            case TOO_MANY_ATTEMPTS -> HttpStatus.TOO_MANY_REQUESTS;
            case NO_FREE_ROOM_ID -> HttpStatus.SERVICE_UNAVAILABLE;
            default -> HttpStatus.BAD_REQUEST;
        };
        return ResponseEntity.status(status).body(new ApiError(e.code(), e.getMessage(), List.of()));
    }

    /** Two saves of the same board or category version at the same moment. */
    @ExceptionHandler(ObjectOptimisticLockingFailureException.class)
    public ResponseEntity<ApiError> optimisticLock(ObjectOptimisticLockingFailureException e) {
        return game(new GameException(ErrorCode.CONFLICT,
                "Dane zostały w międzyczasie zmienione (np. w innym oknie). Wczytaj je ponownie."));
    }

    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class})
    public ResponseEntity<ApiError> unreadable(Exception e) {
        return ResponseEntity.badRequest().body(new ApiError(ErrorCode.BAD_REQUEST,
                "Niepoprawny format danych (to nie jest plik tablicy ani kategorii?).", List.of()));
    }
}
