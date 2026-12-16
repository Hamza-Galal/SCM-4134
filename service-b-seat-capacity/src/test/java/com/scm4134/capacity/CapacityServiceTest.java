package com.scm4134.capacity;

import com.scm4134.capacity.CapacityException.Reason;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CapacityServiceTest {

    private static final String R1 = "4134-R1";
    private static final String R2 = "4134-R2";

    private CapacityService service;

    @BeforeEach
    void setUp() {
        service = new CapacityService(new CapacityProperties(Map.of(R1, 10, R2, 20)));
    }

    @Test
    void reserveReducesRemainingCapacity() {
        CapacityService.CapacityChange change = service.reserve("tx-1", R1, 4);

        assertEquals(6, change.remainingCapacity());
        assertEquals(6, service.getRemaining(R1));
        assertEquals(20, service.getRemaining(R2));
    }

    @Test
    void insufficientCapacityIsRejectedAndLeavesStateUnchanged() {
        CapacityException ex = assertThrows(CapacityException.class, () -> service.reserve("tx-1", R1, 11));

        assertEquals(Reason.INSUFFICIENT_CAPACITY, ex.getReason());
        assertEquals(10, service.getRemaining(R1));
    }

    @Test
    void reservingExactlyTheRemainingCapacityIsAllowed() {
        assertEquals(0, service.reserve("tx-1", R1, 10).remainingCapacity());
    }

    @Test
    void unknownResourceIsRejected() {
        CapacityException ex = assertThrows(CapacityException.class, () -> service.reserve("tx-1", "NOPE", 1));
        assertEquals(Reason.INVALID_ARGUMENT, ex.getReason());
    }

    @Test
    void zeroOrNegativeSeatsAreRejectedWithoutStateChange() {
        assertThrows(CapacityException.class, () -> service.reserve("tx-1", R1, 0));
        assertThrows(CapacityException.class, () -> service.reserve("tx-2", R1, -3));
        assertEquals(10, service.getRemaining(R1));
    }

    @Test
    void blankTransactionIdIsRejected() {
        CapacityException ex = assertThrows(CapacityException.class, () -> service.reserve(" ", R1, 1));
        assertEquals(Reason.INVALID_ARGUMENT, ex.getReason());
    }

    @Test
    void duplicateReservationForSameTransactionIsRejected() {
        service.reserve("tx-1", R1, 2);

        CapacityException ex = assertThrows(CapacityException.class, () -> service.reserve("tx-1", R1, 2));

        assertEquals(Reason.ALREADY_EXISTS, ex.getReason());
        assertEquals(8, service.getRemaining(R1));
    }

    @Test
    void adjustUpAndDownChangesRemainingCapacity() {
        service.reserve("tx-1", R1, 4);

        assertEquals(4, service.adjust("tx-1", 6).remainingCapacity());
        assertEquals(8, service.adjust("tx-1", 2).remainingCapacity());
    }

    @Test
    void adjustBeyondRemainingCapacityIsRejectedAndLeavesStateUnchanged() {
        service.reserve("tx-1", R1, 4);

        CapacityException ex = assertThrows(CapacityException.class, () -> service.adjust("tx-1", 11));

        assertEquals(Reason.INSUFFICIENT_CAPACITY, ex.getReason());
        assertEquals(6, service.getRemaining(R1));
    }

    @Test
    void adjustUnknownTransactionIsNotFound() {
        CapacityException ex = assertThrows(CapacityException.class, () -> service.adjust("missing", 2));
        assertEquals(Reason.NOT_FOUND, ex.getReason());
    }

    @Test
    void releaseRestoresCapacity() {
        service.reserve("tx-1", R1, 4);

        assertEquals(10, service.release("tx-1").remainingCapacity());
        assertEquals(10, service.getRemaining(R1));
    }

    @Test
    void duplicateReleaseIsRejectedAndDoesNotAddCapacityTwice() {
        service.reserve("tx-1", R1, 4);
        service.release("tx-1");

        CapacityException ex = assertThrows(CapacityException.class, () -> service.release("tx-1"));

        assertEquals(Reason.ALREADY_RELEASED, ex.getReason());
        assertEquals(10, service.getRemaining(R1));
    }

    @Test
    void adjustAfterReleaseIsRejected() {
        service.reserve("tx-1", R1, 4);
        service.release("tx-1");

        CapacityException ex = assertThrows(CapacityException.class, () -> service.adjust("tx-1", 2));
        assertEquals(Reason.ALREADY_RELEASED, ex.getReason());
    }

    @Test
    void resetRestoresInitialCapacitiesAndForgetsReservations() {
        service.reserve("tx-1", R1, 4);

        service.reset();

        assertEquals(10, service.getRemaining(R1));
        assertThrows(CapacityException.class, () -> service.release("tx-1"));
    }
}