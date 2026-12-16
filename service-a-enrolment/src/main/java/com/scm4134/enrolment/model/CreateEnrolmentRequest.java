package com.scm4134.enrolment.model;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CreateEnrolmentRequest(
        @Schema(example = "TEAM-A") @NotBlank String teamId,
        @Schema(example = "CS101") @NotBlank String courseId,
        @Schema(example = "4134-R1") @NotBlank String resourceId,
        @Schema(example = "3", description = "Seats requested (1 to the per-enrolment maximum)")
        @NotNull @Positive Integer seats) {
}