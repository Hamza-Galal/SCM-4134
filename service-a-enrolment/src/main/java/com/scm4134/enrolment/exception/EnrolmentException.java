package com.scm4134.enrolment.exception;

public class EnrolmentException extends RuntimeException {

    public enum Kind {
        NOT_FOUND,
        DUPLICATE_ACTIVE,
        RULE_VIOLATION,
        INVALID_STATE
    }

    private final Kind kind;

    public EnrolmentException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }
}