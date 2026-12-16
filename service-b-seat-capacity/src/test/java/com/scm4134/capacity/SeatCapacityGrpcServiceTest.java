package com.scm4134.capacity;

import com.scm4134.contracts.availability.AdjustRequest;
import com.scm4134.contracts.availability.AvailabilityRequest;
import com.scm4134.contracts.availability.ReleaseRequest;
import com.scm4134.contracts.availability.ReserveRequest;
import com.scm4134.contracts.availability.ResetRequest;
import com.scm4134.contracts.availability.SeatCapacityGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class SeatCapacityGrpcServiceTest {

    private Server server;
    private ManagedChannel channel;
    private SeatCapacityGrpc.SeatCapacityBlockingStub stub;

    @BeforeEach
    void startServer() throws IOException {
        CapacityService capacityService =
                new CapacityService(new CapacityProperties(Map.of("4134-R1", 10, "4134-R2", 20)));
        server = ServerBuilder.forPort(0).addService(new SeatCapacityGrpcService(capacityService)).build().start();
        channel = ManagedChannelBuilder.forAddress("localhost", server.getPort()).usePlaintext().build();
        stub = SeatCapacityGrpc.newBlockingStub(channel);
    }

    @AfterEach
    void stopServer() {
        channel.shutdownNow();
        server.shutdownNow();
    }

    private int remaining(String resourceId) {
        return stub.getAvailability(AvailabilityRequest.newBuilder().setResourceId(resourceId).build())
                .getRemainingCapacity();
    }

    private ReserveRequest reserveRequest(String tx, String resource, int seats) {
        return ReserveRequest.newBuilder().setTransactionId(tx).setResourceId(resource).setSeats(seats).build();
    }

    @Test
    void reserveThenReadAvailability() {
        assertEquals(7, stub.reserve(reserveRequest("tx-1", "4134-R1", 3)).getRemainingCapacity());
        assertEquals(7, remaining("4134-R1"));
    }

    @Test
    void insufficientCapacityReturnsResourceExhaustedAndChangesNothing() {
        StatusRuntimeException ex = assertThrows(StatusRuntimeException.class,
                () -> stub.reserve(reserveRequest("tx-1", "4134-R1", 11)));

        assertEquals(Status.Code.RESOURCE_EXHAUSTED, ex.getStatus().getCode());
        assertEquals(10, remaining("4134-R1"));
    }

    @Test
    void invalidResourceReturnsInvalidArgument() {
        StatusRuntimeException ex = assertThrows(StatusRuntimeException.class, () -> remaining("BAD-ID"));
        assertEquals(Status.Code.INVALID_ARGUMENT, ex.getStatus().getCode());
    }

    @Test
    void invalidQuantityReturnsInvalidArgument() {
        StatusRuntimeException ex = assertThrows(StatusRuntimeException.class,
                () -> stub.reserve(reserveRequest("tx-1", "4134-R1", 0)));
        assertEquals(Status.Code.INVALID_ARGUMENT, ex.getStatus().getCode());
    }

    @Test
    void adjustAndReleaseWork() {
        stub.reserve(reserveRequest("tx-1", "4134-R1", 3));

        assertEquals(6, stub.adjust(AdjustRequest.newBuilder().setTransactionId("tx-1").setNewSeats(4).build())
                .getRemainingCapacity());
        assertEquals(10, stub.release(ReleaseRequest.newBuilder().setTransactionId("tx-1").build())
                .getRemainingCapacity());
    }

    @Test
    void duplicateReleaseReturnsFailedPrecondition() {
        stub.reserve(reserveRequest("tx-1", "4134-R1", 3));
        ReleaseRequest release = ReleaseRequest.newBuilder().setTransactionId("tx-1").build();
        stub.release(release);

        StatusRuntimeException ex = assertThrows(StatusRuntimeException.class, () -> stub.release(release));

        assertEquals(Status.Code.FAILED_PRECONDITION, ex.getStatus().getCode());
        assertEquals(10, remaining("4134-R1"));
    }

    @Test
    void resetRestoresInitialData() {
        stub.reserve(reserveRequest("tx-1", "4134-R1", 3));

        stub.reset(ResetRequest.getDefaultInstance());

        assertEquals(10, remaining("4134-R1"));
    }
}