package com.scm4134.enrolment.config;

import com.scm4134.contracts.availability.SeatCapacityGrpc;
import io.grpc.ManagedChannel;
import io.grpc.ManagedChannelBuilder;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class GrpcClientConfig {

    @Bean(destroyMethod = "shutdown")
    public ManagedChannel capacityChannel(@Value("${scm.capacity-service.host}") String host,
                                          @Value("${scm.capacity-service.port}") int port) {
        return ManagedChannelBuilder.forAddress(host, port).usePlaintext().build();
    }

    @Bean
    public SeatCapacityGrpc.SeatCapacityBlockingStub seatCapacityStub(ManagedChannel capacityChannel) {
        return SeatCapacityGrpc.newBlockingStub(capacityChannel);
    }
}