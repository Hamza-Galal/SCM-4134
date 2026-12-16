package com.scm4134.enrolment.service;

import com.scm4134.enrolment.client.CapacityClient;
import com.scm4134.enrolment.exception.EnrolmentException;
import com.scm4134.enrolment.exception.EnrolmentException.Kind;
import com.scm4134.enrolment.model.CreateEnrolmentRequest;
import com.scm4134.enrolment.model.Enrolment;
import com.scm4134.enrolment.model.EnrolmentEvent;
import com.scm4134.enrolment.model.EnrolmentEventType;
import com.scm4134.enrolment.model.EnrolmentStatus;
import com.scm4134.enrolment.model.UpdateEnrolmentRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;


@Service
public class EnrolmentService {

    private final Map<String, Enrolment> enrolments = new ConcurrentHashMap<>();
    private final CapacityClient capacityClient;
    private final ApplicationEventPublisher eventPublisher;
    private final int maxSeatsPerEnrolment;

    public EnrolmentService(CapacityClient capacityClient,
                            ApplicationEventPublisher eventPublisher,
                            @Value("${scm.business.max-seats-per-enrolment}") int maxSeatsPerEnrolment) {
        this.capacityClient = capacityClient;
        this.eventPublisher = eventPublisher;
        this.maxSeatsPerEnrolment = maxSeatsPerEnrolment;
    }

    public synchronized Enrolment create(CreateEnrolmentRequest request) {
        enforceSeatLimit(request.seats());
        boolean alreadyActive = enrolments.values().stream().anyMatch(e ->
                e.status() == EnrolmentStatus.ACTIVE
                        && e.teamId().equals(request.teamId())
                        && e.courseId().equals(request.courseId()));
        if (alreadyActive) {
            throw new EnrolmentException(Kind.DUPLICATE_ACTIVE,
                    "Team %s already has an active enrolment for course %s."
                            .formatted(request.teamId(), request.courseId()));
        }

        String id = UUID.randomUUID().toString();
        int remaining = capacityClient.reserve(id, request.resourceId(), request.seats());

        Instant now = Instant.now();
        Enrolment enrolment = new Enrolment(id, request.teamId(), request.courseId(), request.resourceId(),
                request.seats(), EnrolmentStatus.ACTIVE, now, now);
        enrolments.put(id, enrolment);
        publish(enrolment, EnrolmentEventType.ENROLMENT_CREATED, remaining);
        return enrolment;
    }

    public Enrolment get(String id) {
        Enrolment enrolment = enrolments.get(id);
        if (enrolment == null) {
            throw new EnrolmentException(Kind.NOT_FOUND, "Enrolment " + id + " was not found.");
        }
        return enrolment;
    }

    public synchronized Enrolment update(String id, UpdateEnrolmentRequest request) {
        Enrolment current = get(id);
        requireActive(current, "updated");
        enforceSeatLimit(request.seats());

        int remaining = capacityClient.adjust(id, request.seats());

        Enrolment updated = current.withSeats(request.seats());
        enrolments.put(id, updated);
        publish(updated, EnrolmentEventType.ENROLMENT_UPDATED, remaining);
        return updated;
    }

    public synchronized Enrolment cancel(String id) {
        Enrolment current = get(id);
        requireActive(current, "cancelled again");

        int remaining = capacityClient.release(id);

        Enrolment cancelled = current.cancelled();
        enrolments.put(id, cancelled);
        publish(cancelled, EnrolmentEventType.ENROLMENT_CANCELLED, remaining);
        return cancelled;
    }

    public synchronized void reset() {
        capacityClient.reset();
        enrolments.clear();
    }

    private void enforceSeatLimit(int seats) {
        if (seats > maxSeatsPerEnrolment) {
            throw new EnrolmentException(Kind.RULE_VIOLATION,
                    "An enrolment may contain at most %d seats.".formatted(maxSeatsPerEnrolment));
        }
    }

    private void requireActive(Enrolment enrolment, String action) {
        if (enrolment.status() != EnrolmentStatus.ACTIVE) {
            throw new EnrolmentException(Kind.INVALID_STATE,
                    "Enrolment %s is cancelled and cannot be %s.".formatted(enrolment.id(), action));
        }
    }

    private void publish(Enrolment enrolment, EnrolmentEventType type, int remainingCapacity) {
        eventPublisher.publishEvent(
                new EnrolmentEvent(enrolment.id(), enrolment.resourceId(), type, remainingCapacity));
    }
}