package com.scm4134.enrolment;

import com.scm4134.enrolment.exception.CapacityServiceException;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

class SoapApiTest extends IntegrationTestBase {

    private static String envelope(String resourceId) {
        return """
                <soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:av="http://scm4134.example.com/availability">
                  <soapenv:Header/>
                  <soapenv:Body>
                    <av:GetAvailabilityRequest>
                      <av:resourceId>%s</av:resourceId>
                    </av:GetAvailabilityRequest>
                  </soapenv:Body>
                </soapenv:Envelope>
                """.formatted(resourceId);
    }

    private HttpResponse<String> soap(String resourceId) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/ws"))
                .header("Content-Type", "text/xml; charset=utf-8")
                .header("SOAPAction", "GetAvailability")
                .POST(HttpRequest.BodyPublishers.ofString(envelope(resourceId)))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void wsdlIsPublished() throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/ws/availability.wsdl")).GET().build();
        HttpResponse<String> response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("GetAvailability"));
        assertTrue(response.body().contains("soap:address") || response.body().contains(":address"));
    }

    @Test
    void validRequestReturnsRemainingCapacityFromServiceB() throws Exception {
        when(capacityClient.getRemaining("4134-R1")).thenReturn(4149);

        HttpResponse<String> response = soap("4134-R1");

        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("remainingCapacity>4149<"), response.body());
    }

    @Test
    void invalidResourceReturnsClientSoapFault() throws Exception {
        when(capacityClient.getRemaining("BAD")).thenThrow(
                new CapacityServiceException(CapacityServiceException.Kind.INVALID_REQUEST, "Unknown resource ID: BAD"));

        HttpResponse<String> response = soap("BAD");

        assertEquals(500, response.statusCode());
        assertTrue(response.body().contains("Fault"), response.body());
        assertTrue(response.body().contains("Client"), response.body());
        assertTrue(response.body().contains("Unknown resource ID: BAD"), response.body());
    }

    @Test
    void serviceBFailureReturnsServerSoapFault() throws Exception {
        when(capacityClient.getRemaining("4134-R1")).thenThrow(
                new CapacityServiceException(CapacityServiceException.Kind.UNAVAILABLE, "B is down"));

        HttpResponse<String> response = soap("4134-R1");

        assertEquals(500, response.statusCode());
        assertTrue(response.body().contains("Server"), response.body());
    }
}