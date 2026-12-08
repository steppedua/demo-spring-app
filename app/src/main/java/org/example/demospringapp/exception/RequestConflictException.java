package org.example.demospringapp.exception;

import java.util.UUID;

public class RequestConflictException extends RuntimeException {
    public RequestConflictException(UUID requestId) {
        super("Запрос " + requestId + " уже обработан с другими параметрами.");
    }
}
