package com.scm4134.enrolment.soap;

import com.scm4134.enrolment.client.CapacityClient;
import com.scm4134.enrolment.exception.CapacityServiceException;
import org.springframework.ws.server.endpoint.annotation.Endpoint;
import org.springframework.ws.server.endpoint.annotation.PayloadRoot;
import org.springframework.ws.server.endpoint.annotation.RequestPayload;
import org.springframework.ws.server.endpoint.annotation.ResponsePayload;

@Endpoint
public class AvailabilityEndpoint {

    static final String NAMESPACE = "http://scm4134.example.com/availability";

    private final CapacityClient capacityClient;

    public AvailabilityEndpoint(CapacityClient capacityClient) {
        this.capacityClient = capacityClient;
    }

    @PayloadRoot(namespace = NAMESPACE, localPart = "GetAvailabilityRequest")
    @ResponsePayload
    public GetAvailabilityResponse getAvailability(@RequestPayload GetAvailabilityRequest request) {
        String resourceId = request.getResourceId() == null ? "" : request.getResourceId().trim();
        try {
            GetAvailabilityResponse response = new GetAvailabilityResponse();
            response.setResourceId(resourceId);
            response.setRemainingCapacity(capacityClient.getRemaining(resourceId));
            return response;
        } catch (CapacityServiceException e) {
            if (e.getKind() == CapacityServiceException.Kind.INVALID_REQUEST) {
                throw new InvalidResourceFault(e.getMessage());
            }
            throw new ServiceUnavailableFault(e.getMessage());
        }
    }
}