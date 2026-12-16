package com.scm4134.capacity;

public class CapacityException extends RuntimeException {

    public enum Reason {
        INVALID_ARGUMENT,
        NOT_FOUND,
        ALREADY_EXISTS,
        INSUFFICIENT_CAPACITY,
        ALREADY_RELEASED
    }

    private final Reason reason;

    public CapacityException(Reason reason, String message) {
        super(message);
        this.reason = reason;
    }

    public Reason getReason() {
        return reason;
    }
}