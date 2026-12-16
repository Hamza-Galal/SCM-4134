package com.scm4134.enrolment.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record UpdateEnrolmentRequest(
        @Schema(example = "2", description = "New total number of seats for this enrolment")
        @NotNull @Positive Integer seats) {
}