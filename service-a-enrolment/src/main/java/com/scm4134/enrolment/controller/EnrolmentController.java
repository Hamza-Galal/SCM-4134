package com.scm4134.enrolment.controller;

import com.scm4134.enrolment.model.CreateEnrolmentRequest;
import com.scm4134.enrolment.model.Enrolment;
import com.scm4134.enrolment.model.UpdateEnrolmentRequest;
import com.scm4134.enrolment.service.EnrolmentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;

@RestController
@RequestMapping("/api/enrolments")
@Tag(name = "Enrolments", description = "Create, read, update and cancel enrolments")
public class EnrolmentController {

    private final EnrolmentService enrolmentService;

    public EnrolmentController(EnrolmentService enrolmentService) {
        this.enrolmentService = enrolmentService;
    }

    @PostMapping
    @Operation(summary = "Create an enrolment (reserves the seats in the Seat Capacity Service)")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Enrolment created"),
            @ApiResponse(responseCode = "400", description = "Validation error or unknown resource ID"),
            @ApiResponse(responseCode = "409", description = "Duplicate active enrolment or insufficient capacity"),
            @ApiResponse(responseCode = "422", description = "More seats than allowed per enrolment"),
            @ApiResponse(responseCode = "503", description = "Seat Capacity Service unavailable")})
    public ResponseEntity<Enrolment> create(@Valid @RequestBody CreateEnrolmentRequest request) {
        Enrolment created = enrolmentService.create(request);
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.id()).toUri();
        return ResponseEntity.created(location).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get an enrolment by ID")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Enrolment found"),
            @ApiResponse(responseCode = "404", description = "Enrolment not found")})
    public Enrolment get(@PathVariable String id) {
        return enrolmentService.get(id);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Change the number of seats of an active enrolment (administrators only)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Enrolment updated"),
            @ApiResponse(responseCode = "400", description = "Validation error"),
            @ApiResponse(responseCode = "404", description = "Enrolment not found"),
            @ApiResponse(responseCode = "409", description = "Insufficient capacity or enrolment cancelled"),
            @ApiResponse(responseCode = "422", description = "More seats than allowed per enrolment"),
            @ApiResponse(responseCode = "503", description = "Seat Capacity Service unavailable")})
    public Enrolment update(@PathVariable String id, @Valid @RequestBody UpdateEnrolmentRequest request) {
        return enrolmentService.update(id, request);
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Cancel an enrolment and release its seats (administrators only)")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Enrolment cancelled"),
            @ApiResponse(responseCode = "404", description = "Enrolment not found"),
            @ApiResponse(responseCode = "409", description = "Enrolment already cancelled"),
            @ApiResponse(responseCode = "503", description = "Seat Capacity Service unavailable")})
    public Enrolment cancel(@PathVariable String id) {
        return enrolmentService.cancel(id);
    }
}