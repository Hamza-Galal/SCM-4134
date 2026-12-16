package com.scm4134.enrolment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scm4134.enrolment.exception.CapacityServiceException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.CompletionException;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

class WebSocketApiTest extends IntegrationTestBase {

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final BlockingQueue<String> received = new LinkedBlockingQueue<>();
    private WebSocket webSocket;

    private static final class QueueListener implements WebSocket.Listener {
        private final BlockingQueue<String> queue;
        private final StringBuilder buffer = new StringBuilder();

        QueueListener(BlockingQueue<String> queue) {
            this.queue = queue;
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            buffer.append(data);
            if (last) {
                queue.add(buffer.toString());
                buffer.setLength(0);
            }
            webSocket.request(1);
            return null;
        }
    }

    @AfterEach
    void closeSocket() {
        if (webSocket != null) {
            webSocket.sendClose(WebSocket.NORMAL_CLOSURE, "test finished");
        }
    }

    private WebSocket connect(String token) {
        WebSocket.Builder builder = HttpClient.newHttpClient().newWebSocketBuilder();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return builder.buildAsync(URI.create("ws://localhost:" + port + "/events"), new QueueListener(received)).join();
    }

    private JsonNode next() throws Exception {
        String message = received.poll(5, TimeUnit.SECONDS);
        assertNotNull(message, "Expected a WebSocket message within 5 seconds");
        return MAPPER.readTree(message);
    }

    private void subscribe(String resourceId) {
        webSocket.sendText("{\"action\":\"subscribe\",\"resourceId\":\"" + resourceId + "\"}", true).join();
    }

    @Test
    void handshakeWithoutValidTokenIsRejected() {
        assertThrows(CompletionException.class, () -> connect(null));
        assertThrows(CompletionException.class, () -> connect("not.a.jwt"));
    }

    @Test
    void validSubscriptionIsAcknowledged() throws Exception {
        when(capacityClient.getRemaining("4134-R1")).thenReturn(4154);
        webSocket = connect(JwtTestSupport.userToken());

        subscribe("4134-R1");

        JsonNode ack = next();
        assertEquals("SUBSCRIBED", ack.path("type").asText());
        assertEquals("4134-R1", ack.path("resourceId").asText());
        assertEquals(4154, ack.path("remainingCapacity").asInt());
    }

    @Test
    void invalidResourceSubscriptionReturnsAnError() throws Exception {
        when(capacityClient.getRemaining("BAD")).thenThrow(
                new CapacityServiceException(CapacityServiceException.Kind.INVALID_REQUEST, "Unknown resource ID: BAD"));
        webSocket = connect(JwtTestSupport.userToken());

        subscribe("BAD");

        assertEquals("ERROR", next().path("type").asText());
    }

    @Test
    void malformedMessageReturnsAnError() throws Exception {
        webSocket = connect(JwtTestSupport.userToken());
        webSocket.sendText("this is not json", true).join();
        assertEquals("ERROR", next().path("type").asText());
    }

    @Test
    void eventsForCreateUpdateAndCancelArriveOnTheSameConnection() throws Exception {
        when(capacityClient.getRemaining("4134-R1")).thenReturn(4154);
        when(capacityClient.reserve(anyString(), eq("4134-R1"), eq(3))).thenReturn(4151);
        when(capacityClient.adjust(anyString(), eq(2))).thenReturn(4152);
        when(capacityClient.release(anyString())).thenReturn(4154);
        webSocket = connect(JwtTestSupport.userToken());
        subscribe("4134-R1");
        assertEquals("SUBSCRIBED", next().path("type").asText());

        String id = createEnrolment("TEAM-W", "CS200", 3);
        JsonNode created = next();
        assertEquals("ENROLMENT_CREATED", created.path("eventType").asText());
        assertEquals(id, created.path("transactionId").asText());
        assertEquals("4134-R1", created.path("resourceId").asText());
        assertEquals(4151, created.path("remainingCapacity").asInt());

        putEnrolment(JwtTestSupport.adminToken(), id, "{\"seats\":2}");
        JsonNode updated = next();
        assertEquals("ENROLMENT_UPDATED", updated.path("eventType").asText());
        assertEquals(4152, updated.path("remainingCapacity").asInt());

        deleteEnrolment(JwtTestSupport.adminToken(), id);
        JsonNode cancelled = next();
        assertEquals("ENROLMENT_CANCELLED", cancelled.path("eventType").asText());
        assertEquals(4154, cancelled.path("remainingCapacity").asInt());
    }

    @Test
    void failedRestOperationEmitsNoEvent() throws Exception {
        when(capacityClient.getRemaining("4134-R1")).thenReturn(4154);
        when(capacityClient.reserve(anyString(), anyString(), anyInt())).thenThrow(
                new CapacityServiceException(CapacityServiceException.Kind.INSUFFICIENT_CAPACITY, "no seats"));
        webSocket = connect(JwtTestSupport.userToken());
        subscribe("4134-R1");
        next();   
        postEnrolment(JwtTestSupport.userToken(), createBody("TEAM-W", "CS200", 3));   
        postEnrolment(JwtTestSupport.userToken(), createBody("TEAM-W", "CS200", 6));   

        assertNull(received.poll(700, TimeUnit.MILLISECONDS), "No event may be sent for failed operations");
    }

    @Test
    void subscribersOfAnotherResourceGetNothing() throws Exception {
        when(capacityClient.getRemaining("4134-R2")).thenReturn(4159);
        when(capacityClient.reserve(anyString(), eq("4134-R1"), anyInt())).thenReturn(4151);
        webSocket = connect(JwtTestSupport.userToken());
        subscribe("4134-R2");
        next();  

        createEnrolment("TEAM-W", "CS200", 3);   

        assertNull(received.poll(700, TimeUnit.MILLISECONDS));
    }
}