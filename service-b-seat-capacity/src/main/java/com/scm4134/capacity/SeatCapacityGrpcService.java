package com.scm4134.capacity;

import com.scm4134.contracts.availability.AdjustRequest;
import com.scm4134.contracts.availability.AvailabilityReply;
import com.scm4134.contracts.availability.AvailabilityRequest;
import com.scm4134.contracts.availability.CapacityReply;
import com.scm4134.contracts.availability.ReleaseRequest;
import com.scm4134.contracts.availability.ReserveRequest;
import com.scm4134.contracts.availability.ResetReply;
import com.scm4134.contracts.availability.ResetRequest;
import com.scm4134.contracts.availability.SeatCapacityGrpc;
import io.grpc.Status;
import io.grpc.StatusRuntimeException;
import io.grpc.stub.StreamObserver;
import org.springframework.stereotype.Component;

import java.util.function.Supplier;

@Component
public class SeatCapacityGrpcService extends SeatCapacityGrpc.SeatCapacityImplBase {

    private final CapacityService capacityService;

    public SeatCapacityGrpcService(CapacityService capacityService) {
        this.capacityService = capacityService;
    }

    @Override
    public void getAvailability(AvailabilityRequest request, StreamObserver<AvailabilityReply> observer) {
        try {
            int remaining = capacityService.getRemaining(request.getResourceId());
            observer.onNext(AvailabilityReply.newBuilder()
                    .setResourceId(request.getResourceId())
                    .setRemainingCapacity(remaining)
                    .build());
            observer.onCompleted();
        } catch (CapacityException e) {
            observer.onError(toGrpcError(e));
        }
    }

    @Override
    public void reserve(ReserveRequest request, StreamObserver<CapacityReply> observer) {
        reply(observer, () -> capacityService.reserve(
                request.getTransactionId(), request.getResourceId(), request.getSeats()));
    }

    @Override
    public void adjust(AdjustRequest request, StreamObserver<CapacityReply> observer) {
        reply(observer, () -> capacityService.adjust(request.getTransactionId(), request.getNewSeats()));
    }

    @Override
    public void release(ReleaseRequest request, StreamObserver<CapacityReply> observer) {
        reply(observer, () -> capacityService.release(request.getTransactionId()));
    }

    @Override
    public void reset(ResetRequest request, StreamObserver<ResetReply> observer) {
        capacityService.reset();
        observer.onNext(ResetReply.getDefaultInstance());
        observer.onCompleted();
    }

    private void reply(StreamObserver<CapacityReply> observer, Supplier<CapacityService.CapacityChange> operation) {
        try {
            CapacityService.CapacityChange change = operation.get();
            observer.onNext(CapacityReply.newBuilder()
                    .setTransactionId(change.transactionId())
                    .setResourceId(change.resourceId())
                    .setSeats(change.seats())
                    .setRemainingCapacity(change.remainingCapacity())
                    .build());
            observer.onCompleted();
        } catch (CapacityException e) {
            observer.onError(toGrpcError(e));
        }
    }

    private static StatusRuntimeException toGrpcError(CapacityException e) {
        Status status = switch (e.getReason()) {
            case INVALID_ARGUMENT -> Status.INVALID_ARGUMENT;
            case NOT_FOUND -> Status.NOT_FOUND;
            case ALREADY_EXISTS -> Status.ALREADY_EXISTS;
            case INSUFFICIENT_CAPACITY -> Status.RESOURCE_EXHAUSTED;
            case ALREADY_RELEASED -> Status.FAILED_PRECONDITION;
        };
        return status.withDescription(e.getMessage()).asRuntimeException();
    }
}