package com.scm4134.enrolment.exception;

public class CapacityServiceException extends RuntimeException {

    public enum Kind {
        INVALID_REQUEST,
        NOT_FOUND,
        INSUFFICIENT_CAPACITY,
        CONFLICT,
        UNAVAILABLE
    }

    private final Kind kind;

    public CapacityServiceException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public CapacityServiceException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }
}