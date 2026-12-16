package com.scm4134.capacity;

import com.scm4134.capacity.CapacityException.Reason;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;


@Service
public class CapacityService {

    public record CapacityChange(String transactionId, String resourceId, int seats, int remainingCapacity) {
    }

    private record Reservation(String resourceId, int seats, boolean released) {
    }

    private final Map<String, Integer> initialCapacity;
    private final Map<String, Integer> remaining = new HashMap<>();
    private final Map<String, Reservation> reservations = new HashMap<>();

    public CapacityService(CapacityProperties properties) {
        this.initialCapacity = Map.copyOf(properties.initial());
        reset();
    }

    public synchronized void reset() {
        remaining.clear();
        reservations.clear();
        remaining.putAll(initialCapacity);
    }

    public synchronized int getRemaining(String resourceId) {
        requireKnownResource(resourceId);
        return remaining.get(resourceId);
    }

    public synchronized CapacityChange reserve(String transactionId, String resourceId, int seats) {
        requireTransactionId(transactionId);
        requireKnownResource(resourceId);
        requirePositive(seats);
        if (reservations.containsKey(transactionId)) {
            throw new CapacityException(Reason.ALREADY_EXISTS,
                    "A reservation already exists for transaction " + transactionId);
        }
        int available = remaining.get(resourceId);
        if (seats > available) {
            throw insufficient(seats, available, resourceId);
        }
        int newRemaining = available - seats;
        remaining.put(resourceId, newRemaining);
        reservations.put(transactionId, new Reservation(resourceId, seats, false));
        return new CapacityChange(transactionId, resourceId, seats, newRemaining);
    }

    public synchronized CapacityChange adjust(String transactionId, int newSeats) {
        requireTransactionId(transactionId);
        Reservation reservation = requireActiveReservation(transactionId);
        requirePositive(newSeats);
        String resourceId = reservation.resourceId();
        int available = remaining.get(resourceId);
        int extraSeatsNeeded = newSeats - reservation.seats();
        if (extraSeatsNeeded > available) {
            throw insufficient(extraSeatsNeeded, available, resourceId);
        }
        int newRemaining = available - extraSeatsNeeded;
        remaining.put(resourceId, newRemaining);
        reservations.put(transactionId, new Reservation(resourceId, newSeats, false));
        return new CapacityChange(transactionId, resourceId, newSeats, newRemaining);
    }

    public synchronized CapacityChange release(String transactionId) {
        requireTransactionId(transactionId);
        Reservation reservation = requireActiveReservation(transactionId);
        String resourceId = reservation.resourceId();
        int newRemaining = remaining.get(resourceId) + reservation.seats();
        remaining.put(resourceId, newRemaining);
        reservations.put(transactionId, new Reservation(resourceId, reservation.seats(), true));
        return new CapacityChange(transactionId, resourceId, reservation.seats(), newRemaining);
    }

    private Reservation requireActiveReservation(String transactionId) {
        Reservation reservation = reservations.get(transactionId);
        if (reservation == null) {
            throw new CapacityException(Reason.NOT_FOUND, "No reservation for transaction " + transactionId);
        }
        if (reservation.released()) {
            throw new CapacityException(Reason.ALREADY_RELEASED,
                    "Reservation for transaction " + transactionId + " was already released");
        }
        return reservation;
    }

    private void requireTransactionId(String transactionId) {
        if (transactionId == null || transactionId.isBlank()) {
            throw new CapacityException(Reason.INVALID_ARGUMENT, "Transaction ID must not be blank");
        }
    }

    private void requireKnownResource(String resourceId) {
        if (resourceId == null || !initialCapacity.containsKey(resourceId)) {
            throw new CapacityException(Reason.INVALID_ARGUMENT, "Unknown resource ID: " + resourceId);
        }
    }

    private void requirePositive(int seats) {
        if (seats <= 0) {
            throw new CapacityException(Reason.INVALID_ARGUMENT, "Seats must be greater than zero");
        }
    }

    private CapacityException insufficient(int requested, int available, String resourceId) {
        return new CapacityException(Reason.INSUFFICIENT_CAPACITY,
                "Requested %d additional seats but only %d remain for resource %s"
                        .formatted(requested, available, resourceId));
    }
}