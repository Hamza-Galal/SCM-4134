package com.scm4134.enrolment.model;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record Enrolment(
        @Schema(example = "0b8f6a5e-7d52-4c0e-9d3c-1f0f5b7a9c11") String id,
        @Schema(example = "TEAM-A") String teamId,
        @Schema(example = "CS101") String courseId,
        @Schema(example = "4134-R1") String resourceId,
        @Schema(example = "3") int seats,
        @Schema(example = "ACTIVE") EnrolmentStatus status,
        @Schema(example = "2026-12-16T10:15:30Z") Instant createdAt,
        @Schema(example = "2026-12-16T10:15:30Z") Instant updatedAt) {

    public Enrolment withSeats(int newSeats) {
        return new Enrolment(id, teamId, courseId, resourceId, newSeats, status, createdAt, Instant.now());
    }

    public Enrolment cancelled() {
        return new Enrolment(id, teamId, courseId, resourceId, seats, EnrolmentStatus.CANCELLED, createdAt, Instant.now());
    }
}