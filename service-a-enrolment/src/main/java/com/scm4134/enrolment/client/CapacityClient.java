package com.scm4134.enrolment.client;

import com.scm4134.contracts.availability.AdjustRequest;
import com.scm4134.contracts.availability.AvailabilityRequest;
import com.scm4134.contracts.availability.ReleaseRequest;
import com.scm4134.contracts.availability.ReserveRequest;
import com.scm4134.contracts.availability.ResetRequest;
import com.scm4134.contracts.availability.SeatCapacityGrpc;
import com.scm4134.enrolment.exception.CapacityServiceException;
import com.scm4134.enrolment.exception.CapacityServiceException.Kind;
import io.grpc.StatusRuntimeException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;
import java.util.function.Function;


@Component
public class CapacityClient {

    private final SeatCapacityGrpc.SeatCapacityBlockingStub stub;
    private final long timeoutMs;

    public CapacityClient(SeatCapacityGrpc.SeatCapacityBlockingStub stub,
                          @Value("${scm.capacity-service.timeout-ms}") long timeoutMs) {
        this.stub = stub;
        this.timeoutMs = timeoutMs;
    }

    public int getRemaining(String resourceId) {
        return call(s -> s.getAvailability(AvailabilityRequest.newBuilder().setResourceId(resourceId).build())
                .getRemainingCapacity());
    }

    public int reserve(String transactionId, String resourceId, int seats) {
        return call(s -> s.reserve(ReserveRequest.newBuilder()
                        .setTransactionId(transactionId)
                        .setResourceId(resourceId)
                        .setSeats(seats)
                        .build())
                .getRemainingCapacity());
    }

    public int adjust(String transactionId, int newSeats) {
        return call(s -> s.adjust(AdjustRequest.newBuilder()
                        .setTransactionId(transactionId)
                        .setNewSeats(newSeats)
                        .build())
                .getRemainingCapacity());
    }

    public int release(String transactionId) {
        return call(s -> s.release(ReleaseRequest.newBuilder().setTransactionId(transactionId).build())
                .getRemainingCapacity());
    }

    public void reset() {
        call(s -> s.reset(ResetRequest.getDefaultInstance()));
    }

    private <T> T call(Function<SeatCapacityGrpc.SeatCapacityBlockingStub, T> rpc) {
        try {
            return rpc.apply(stub.withDeadlineAfter(timeoutMs, TimeUnit.MILLISECONDS));
        } catch (StatusRuntimeException e) {
            throw translate(e);
        }
    }

    private static CapacityServiceException translate(StatusRuntimeException e) {
        String description = e.getStatus().getDescription();
        String detail = description != null ? description : e.getStatus().getCode().name();
        return switch (e.getStatus().getCode()) {
            case INVALID_ARGUMENT -> new CapacityServiceException(Kind.INVALID_REQUEST, detail, e);
            case NOT_FOUND -> new CapacityServiceException(Kind.NOT_FOUND, detail, e);
            case RESOURCE_EXHAUSTED -> new CapacityServiceException(Kind.INSUFFICIENT_CAPACITY, detail, e);
            case ALREADY_EXISTS, FAILED_PRECONDITION -> new CapacityServiceException(Kind.CONFLICT, detail, e);
            default -> new CapacityServiceException(Kind.UNAVAILABLE,
                    "Seat Capacity Service is unavailable (" + e.getStatus().getCode() + ")", e);
        };
    }
}