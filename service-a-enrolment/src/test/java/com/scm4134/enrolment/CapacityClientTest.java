package com.scm4134.enrolment;

import com.scm4134.contracts.availability.CapacityReply;
import com.scm4134.contracts.availability.ReserveRequest;
import com.scm4134.contracts.availability.SeatCapacityGrpc;
import com.scm4134.enrolment.client.CapacityClient;
import com.scm4134.enrolment.exception.CapacityServiceException;
import io.grpc.BindableService;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import io.grpc.Server;
import io.grpc.ServerBuilder;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.io.IOException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class CapacityClientTest {

    private Server server;
    private ManagedChannel channel;

    @AfterEach
    void tearDown() {
        if (channel != null) {
            channel.shutdownNow();
        }
        if (server != null) {
            server.shutdownNow();
        }
    }

    private CapacityClient clientFor(BindableService service) throws IOException {
        server = ServerBuilder.forPort(0).addService(service).build().start();
        channel = ManagedChannelBuilder.forAddress("localhost", server.getPort()).usePlaintext().build();
        return new CapacityClient(SeatCapacityGrpc.newBlockingStub(channel), 2000);
    }

    @Test
    void successfulReserveReturnsRemainingCapacityFromServiceB() throws IOException {
        CapacityClient client = clientFor(new SeatCapacityGrpc.SeatCapacityImplBase() {
            @Override
            public void reserve(ReserveRequest request, StreamObserver<CapacityReply> observer) {
                observer.onNext(CapacityReply.newBuilder()
                        .setTransactionId(request.getTransactionId())
                        .setResourceId(request.getResourceId())
                        .setSeats(request.getSeats())
                        .setRemainingCapacity(4151)
                        .build());
                observer.onCompleted();
            }
        });

        assertEquals(4151, client.reserve("tx-1", "4134-R1", 3));
    }

    @ParameterizedTest
    @CsvSource({
            "INVALID_ARGUMENT,INVALID_REQUEST",
            "NOT_FOUND,NOT_FOUND",
            "RESOURCE_EXHAUSTED,INSUFFICIENT_CAPACITY",
            "ALREADY_EXISTS,CONFLICT",
            "FAILED_PRECONDITION,CONFLICT",
            "INTERNAL,UNAVAILABLE"
    })
    void grpcStatusIsTranslated(Status.Code code, CapacityServiceException.Kind expected) throws IOException {
        CapacityClient client = clientFor(new SeatCapacityGrpc.SeatCapacityImplBase() {
            @Override
            public void reserve(ReserveRequest request, StreamObserver<CapacityReply> observer) {
                observer.onError(Status.fromCode(code).withDescription("rejected by B").asRuntimeException());
            }
        });

        CapacityServiceException ex = assertThrows(CapacityServiceException.class,
                () -> client.reserve("tx-1", "4134-R1", 3));

        assertEquals(expected, ex.getKind());
    }

    @Test
    void unreachableServiceBIsReportedAsUnavailable() throws Exception {
        CapacityClient client = clientFor(new SeatCapacityGrpc.SeatCapacityImplBase() { });
        server.shutdownNow();
        server.awaitTermination();

        CapacityServiceException ex = assertThrows(CapacityServiceException.class,
                () -> client.getRemaining("4134-R1"));

        assertEquals(CapacityServiceException.Kind.UNAVAILABLE, ex.getKind());
    }
}