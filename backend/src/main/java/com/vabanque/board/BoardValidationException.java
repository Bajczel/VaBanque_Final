package com.vabanque.board;

import com.vabanque.common.ErrorCode;
import com.vabanque.common.GameException;

import java.util.List;

/** A board that cannot be saved; {@link #errors()} lists every problem with its location. */
public class BoardValidationException extends GameException {

    private final List<String> errors;

    public BoardValidationException(List<String> errors) {
        this("Tablica zawiera błędy (" + errors.size() + ").", errors);
    }

    public BoardValidationException(String message, List<String> errors) {
        super(ErrorCode.VALIDATION_FAILED, message);
        this.errors = List.copyOf(errors);
    }

    public List<String> errors() {
        return errors;
    }
}
