package com.scm4134.enrolment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scm4134.enrolment.exception.CapacityServiceException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;

import java.io.IOException;
import java.nio.file.Path;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class EnrolmentRestApiTest extends IntegrationTestBase {

    @Value("${scm.business.max-seats-per-enrolment}")
    private int maxSeatsPerEnrolment;

    private final String user = JwtTestSupport.userToken();
    private final String admin = JwtTestSupport.adminToken();

    @Test
    void createReturns201WithLocationAndReservesSeats() throws Exception {
        when(capacityClient.reserve(anyString(), eq("4134-R1"), eq(3))).thenReturn(4151);

        postEnrolment(user, createBody("TEAM-A", "CS101", 3))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", containsString("/api/enrolments/")))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.seats").value(3))
                .andExpect(jsonPath("$.resourceId").value("4134-R1"));

        verify(capacityClient, times(1)).reserve(anyString(), eq("4134-R1"), eq(3));
    }

    @Test
    void getReturnsTheEnrolmentAndUnknownIdIs404() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        String id = createEnrolment("TEAM-A", "CS101", 3);

        getEnrolment(user, id).andExpect(status().isOk()).andExpect(jsonPath("$.id").value(id));
        getEnrolment(user, "does-not-exist").andExpect(status().isNotFound());
    }

    @Test
    void invalidBodiesAreRejectedWith400() throws Exception {
        postEnrolment(user, "{}").andExpect(status().isBadRequest());
        postEnrolment(user, createBody("TEAM-A", "CS101", 0)).andExpect(status().isBadRequest());
        postEnrolment(user, createBody("TEAM-A", "CS101", -2)).andExpect(status().isBadRequest());
        postEnrolment(user, "not json").andExpect(status().isBadRequest());
        verify(capacityClient, never()).reserve(anyString(), anyString(), anyInt());
    }

    @Test
    void fiveSeatsIsAcceptedAndSixSeatsIsRejectedWith422() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4149);

        postEnrolment(user, createBody("TEAM-A", "CS101", 5)).andExpect(status().isCreated());
        postEnrolment(user, createBody("TEAM-B", "CS101", 6)).andExpect(status().isUnprocessableEntity());

        verify(capacityClient, times(1)).reserve(anyString(), anyString(), anyInt());
    }

    @Test
    void duplicateActiveEnrolmentReturns409() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        createEnrolment("TEAM-A", "CS101", 3);

        postEnrolment(user, createBody("TEAM-A", "CS101", 1)).andExpect(status().isConflict());

        verify(capacityClient, times(1)).reserve(anyString(), anyString(), anyInt());
    }

    @Test
    void insufficientCapacityReturns409AndNothingIsStored() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt()))
                .thenThrow(new CapacityServiceException(CapacityServiceException.Kind.INSUFFICIENT_CAPACITY, "no seats"))
                .thenReturn(4000);

        postEnrolment(user, createBody("TEAM-A", "CS101", 3)).andExpect(status().isConflict());

        postEnrolment(user, createBody("TEAM-A", "CS101", 3)).andExpect(status().isCreated());
    }

    @Test
    void unknownResourceReturns400() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt()))
                .thenThrow(new CapacityServiceException(CapacityServiceException.Kind.INVALID_REQUEST, "Unknown resource ID"));

        postEnrolment(user, createBody("TEAM-A", "CS101", 3)).andExpect(status().isBadRequest());
    }

    @Test
    void serviceBFailureReturns503AndNoSuccessfulTransaction() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt()))
                .thenThrow(new CapacityServiceException(CapacityServiceException.Kind.UNAVAILABLE, "B is down"))
                .thenReturn(4000);

        postEnrolment(user, createBody("TEAM-A", "CS101", 3)).andExpect(status().isServiceUnavailable());
        postEnrolment(user, createBody("TEAM-A", "CS101", 3)).andExpect(status().isCreated());
    }

    @Test
    void adminUpdateAdjustsSeats() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        when(capacityClient.adjust(anyString(), eq(2))).thenReturn(4152);
        String id = createEnrolment("TEAM-A", "CS101", 3);

        putEnrolment(admin, id, "{\"seats\":2}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.seats").value(2));
    }

    @Test
    void rejectedUpdateLeavesTheEnrolmentUnchanged() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        when(capacityClient.adjust(anyString(), eq(5)))
                .thenThrow(new CapacityServiceException(CapacityServiceException.Kind.INSUFFICIENT_CAPACITY, "no seats"));
        String id = createEnrolment("TEAM-A", "CS101", 3);

        putEnrolment(admin, id, "{\"seats\":5}").andExpect(status().isConflict());
        putEnrolment(admin, id, "{\"seats\":6}").andExpect(status().isUnprocessableEntity());

        getEnrolment(user, id).andExpect(jsonPath("$.seats").value(3));
    }

    @Test
    void adminDeleteCancelsOnceAndASecondDeleteIs409() throws Exception {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        when(capacityClient.release(anyString())).thenReturn(4154);
        String id = createEnrolment("TEAM-A", "CS101", 3);

        deleteEnrolment(admin, id).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"));
        deleteEnrolment(admin, id).andExpect(status().isConflict());

        verify(capacityClient, times(1)).release(anyString());
    }

    @Test
    void seatLimitMatchesAssignmentConfigFile() throws IOException {
        JsonNode config = new ObjectMapper().readTree(Path.of("..", "assignment-config.json").toFile());
        assertEquals(config.path("businessRules").path("maxSeatsPerEnrolment").asInt(), maxSeatsPerEnrolment);
    }
}