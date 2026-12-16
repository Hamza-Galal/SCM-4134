package com.scm4134.enrolment.model;

public record EnrolmentEvent(
        String transactionId,
        String resourceId,
        EnrolmentEventType eventType,
        int remainingCapacity) {
}