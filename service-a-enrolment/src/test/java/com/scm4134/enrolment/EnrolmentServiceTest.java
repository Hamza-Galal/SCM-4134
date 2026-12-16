package com.scm4134.enrolment;

import com.scm4134.enrolment.client.CapacityClient;
import com.scm4134.enrolment.exception.CapacityServiceException;
import com.scm4134.enrolment.exception.EnrolmentException;
import com.scm4134.enrolment.model.CreateEnrolmentRequest;
import com.scm4134.enrolment.model.Enrolment;
import com.scm4134.enrolment.model.EnrolmentEvent;
import com.scm4134.enrolment.model.EnrolmentEventType;
import com.scm4134.enrolment.model.EnrolmentStatus;
import com.scm4134.enrolment.model.UpdateEnrolmentRequest;
import com.scm4134.enrolment.service.EnrolmentService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnrolmentServiceTest {

    @Mock
    private CapacityClient capacityClient;
    @Mock
    private ApplicationEventPublisher eventPublisher;

    private EnrolmentService service;

    @BeforeEach
    void setUp() {
        service = new EnrolmentService(capacityClient, eventPublisher, 5);
    }

    private static CreateEnrolmentRequest request(String team, String course, int seats) {
        return new CreateEnrolmentRequest(team, course, "4134-R1", seats);
    }

    private static CapacityServiceException capacityFailure(CapacityServiceException.Kind kind) {
        return new CapacityServiceException(kind, "failure from Service B");
    }

    @Test
    void validEnrolmentReservesCapacityStoresItAndPublishesEvent() {
        when(capacityClient.reserve(anyString(), eq("4134-R1"), eq(3))).thenReturn(4151);

        Enrolment enrolment = service.create(request("TEAM-A", "CS101", 3));

        assertEquals(EnrolmentStatus.ACTIVE, enrolment.status());
        assertEquals(enrolment, service.get(enrolment.id()));
        ArgumentCaptor<EnrolmentEvent> event = ArgumentCaptor.forClass(EnrolmentEvent.class);
        verify(eventPublisher).publishEvent(event.capture());
        assertEquals(EnrolmentEventType.ENROLMENT_CREATED, event.getValue().eventType());
        assertEquals(4151, event.getValue().remainingCapacity());
        assertEquals(enrolment.id(), event.getValue().transactionId());
    }

    @Test
    void duplicateActiveEnrolmentIsRejectedWithoutCallingServiceB() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4000);
        service.create(request("TEAM-A", "CS101", 2));

        EnrolmentException ex = assertThrows(EnrolmentException.class,
                () -> service.create(request("TEAM-A", "CS101", 1)));

        assertEquals(EnrolmentException.Kind.DUPLICATE_ACTIVE, ex.getKind());
        verify(capacityClient, times(1)).reserve(anyString(), anyString(), anyInt());
    }

    @Test
    void sameTeamMayEnrolInADifferentCourse() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4000);
        service.create(request("TEAM-A", "CS101", 2));
        service.create(request("TEAM-A", "CS102", 2));
        verify(capacityClient, times(2)).reserve(anyString(), anyString(), anyInt());
    }

    @Test
    void fiveSeatsIsAllowed() {
        when(capacityClient.reserve(anyString(), anyString(), eq(5))).thenReturn(4149);
        assertEquals(5, service.create(request("TEAM-A", "CS101", 5)).seats());
    }

    @Test
    void sixSeatsIsRejectedBeforeServiceBIsCalled() {
        EnrolmentException ex = assertThrows(EnrolmentException.class,
                () -> service.create(request("TEAM-A", "CS101", 6)));

        assertEquals(EnrolmentException.Kind.RULE_VIOLATION, ex.getKind());
        verifyNoInteractions(capacityClient, eventPublisher);
    }

    @Test
    void insufficientCapacityStoresNothingAndPublishesNothing() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt()))
                .thenThrow(capacityFailure(CapacityServiceException.Kind.INSUFFICIENT_CAPACITY))
                .thenReturn(4000);

        assertThrows(CapacityServiceException.class, () -> service.create(request("TEAM-A", "CS101", 3)));
        verifyNoInteractions(eventPublisher);

        assertEquals(EnrolmentStatus.ACTIVE, service.create(request("TEAM-A", "CS101", 3)).status());
    }

    @Test
    void serviceBUnavailableDoesNotProduceASuccessfulEnrolment() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt()))
                .thenThrow(capacityFailure(CapacityServiceException.Kind.UNAVAILABLE))
                .thenReturn(4000);

        CapacityServiceException ex = assertThrows(CapacityServiceException.class,
                () -> service.create(request("TEAM-A", "CS101", 3)));

        assertEquals(CapacityServiceException.Kind.UNAVAILABLE, ex.getKind());
        verifyNoInteractions(eventPublisher);
        assertEquals(EnrolmentStatus.ACTIVE, service.create(request("TEAM-A", "CS101", 3)).status());
    }

    @Test
    void updateAdjustsCapacityAndPublishesEvent() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        when(capacityClient.adjust(anyString(), eq(2))).thenReturn(4152);
        Enrolment created = service.create(request("TEAM-A", "CS101", 3));

        Enrolment updated = service.update(created.id(), new UpdateEnrolmentRequest(2));

        assertEquals(2, updated.seats());
        ArgumentCaptor<EnrolmentEvent> events = ArgumentCaptor.forClass(EnrolmentEvent.class);
        verify(eventPublisher, times(2)).publishEvent(events.capture());
        assertEquals(EnrolmentEventType.ENROLMENT_UPDATED, events.getAllValues().get(1).eventType());
        assertEquals(4152, events.getAllValues().get(1).remainingCapacity());
    }

    @Test
    void updateAboveSeatLimitIsRejectedBeforeServiceBIsCalled() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        Enrolment created = service.create(request("TEAM-A", "CS101", 3));

        EnrolmentException ex = assertThrows(EnrolmentException.class,
                () -> service.update(created.id(), new UpdateEnrolmentRequest(6)));

        assertEquals(EnrolmentException.Kind.RULE_VIOLATION, ex.getKind());
        verify(capacityClient, never()).adjust(anyString(), anyInt());
        assertEquals(3, service.get(created.id()).seats());
    }

    @Test
    void updateRejectedByServiceBKeepsTheOldSeatCountAndPublishesNothingNew() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        when(capacityClient.adjust(anyString(), eq(5)))
                .thenThrow(capacityFailure(CapacityServiceException.Kind.INSUFFICIENT_CAPACITY));
        Enrolment created = service.create(request("TEAM-A", "CS101", 3));

        assertThrows(CapacityServiceException.class,
                () -> service.update(created.id(), new UpdateEnrolmentRequest(5)));

        assertEquals(3, service.get(created.id()).seats());
        verify(eventPublisher, times(1)).publishEvent(any(EnrolmentEvent.class));  
    }

    @Test
    void cancelReleasesCapacityExactlyOnce() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        when(capacityClient.release(anyString())).thenReturn(4154);
        Enrolment created = service.create(request("TEAM-A", "CS101", 3));

        Enrolment cancelled = service.cancel(created.id());
        EnrolmentException ex = assertThrows(EnrolmentException.class, () -> service.cancel(created.id()));

        assertEquals(EnrolmentStatus.CANCELLED, cancelled.status());
        assertEquals(EnrolmentException.Kind.INVALID_STATE, ex.getKind());
        verify(capacityClient, times(1)).release(anyString());
    }

    @Test
    void failedReleaseKeepsTheEnrolmentActive() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        when(capacityClient.release(anyString()))
                .thenThrow(capacityFailure(CapacityServiceException.Kind.UNAVAILABLE));
        Enrolment created = service.create(request("TEAM-A", "CS101", 3));

        assertThrows(CapacityServiceException.class, () -> service.cancel(created.id()));

        assertEquals(EnrolmentStatus.ACTIVE, service.get(created.id()).status());
    }

    @Test
    void cancelledEnrolmentNoLongerBlocksTheTeam() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4000);
        when(capacityClient.release(anyString())).thenReturn(4003);
        Enrolment first = service.create(request("TEAM-A", "CS101", 3));
        service.cancel(first.id());

        Enrolment second = service.create(request("TEAM-A", "CS101", 3));

        assertEquals(EnrolmentStatus.ACTIVE, second.status());
    }

    @Test
    void unknownEnrolmentIsNotFound() {
        EnrolmentException ex = assertThrows(EnrolmentException.class, () -> service.get("missing"));
        assertEquals(EnrolmentException.Kind.NOT_FOUND, ex.getKind());
    }

    @Test
    void resetResetsServiceBAndForgetsAllEnrolments() {
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenReturn(4151);
        Enrolment created = service.create(request("TEAM-A", "CS101", 3));

        service.reset();

        verify(capacityClient).reset();
        assertThrows(EnrolmentException.class, () -> service.get(created.id()));
    }
}