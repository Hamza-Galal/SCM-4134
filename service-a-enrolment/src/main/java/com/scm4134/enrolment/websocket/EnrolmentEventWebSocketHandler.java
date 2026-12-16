package com.scm4134.enrolment.websocket;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.scm4134.enrolment.client.CapacityClient;
import com.scm4134.enrolment.exception.CapacityServiceException;
import com.scm4134.enrolment.model.EnrolmentEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;


@Component
public class EnrolmentEventWebSocketHandler extends TextWebSocketHandler {

    private static final Logger log = LoggerFactory.getLogger(EnrolmentEventWebSocketHandler.class);

    private final CapacityClient capacityClient;
    private final ObjectMapper objectMapper;
    private final Map<String, WebSocketSession> sessions = new ConcurrentHashMap<>();
    private final Map<String, Set<String>> subscribers = new ConcurrentHashMap<>();

    public EnrolmentEventWebSocketHandler(CapacityClient capacityClient, ObjectMapper objectMapper) {
        this.capacityClient = capacityClient;
        this.objectMapper = objectMapper;
    }

    @Override
    public void afterConnectionEstablished(WebSocketSession session) {
        sessions.put(session.getId(), new ConcurrentWebSocketSessionDecorator(session, 5_000, 64 * 1024));
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        sessions.remove(session.getId());
        subscribers.values().forEach(ids -> ids.remove(session.getId()));
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) {
        String sessionId = session.getId();
        JsonNode json;
        try {
            json = objectMapper.readTree(message.getPayload());
        } catch (JsonProcessingException e) {
            send(sessionId, error("The message must be valid JSON."));
            return;
        }

        String action = json.path("action").asText("");
        String resourceId = json.path("resourceId").asText("").trim();
        if (!"subscribe".equals(action) || resourceId.isEmpty()) {
            send(sessionId, error("Expected {\"action\":\"subscribe\",\"resourceId\":\"<resource id>\"}."));
            return;
        }

        try {
            int remaining = capacityClient.getRemaining(resourceId);   
            subscribers.computeIfAbsent(resourceId, key -> ConcurrentHashMap.newKeySet()).add(sessionId);
            send(sessionId, Map.of("type", "SUBSCRIBED", "resourceId", resourceId, "remainingCapacity", remaining));
        } catch (CapacityServiceException e) {
            send(sessionId, error(e.getMessage()));
        }
    }

    @EventListener
    public void onEnrolmentEvent(EnrolmentEvent event) {
        for (String sessionId : subscribers.getOrDefault(event.resourceId(), Set.of())) {
            send(sessionId, event);
        }
    }

    private static Map<String, String> error(String message) {
        return Map.of("type", "ERROR", "message", message);
    }

    private void send(String sessionId, Object payload) {
        WebSocketSession session = sessions.get(sessionId);
        if (session == null) {
            return;
        }
        try {
            session.sendMessage(new TextMessage(objectMapper.writeValueAsString(payload)));
        } catch (Exception e) {
            log.warn("Could not send WebSocket message to session {}: {}", sessionId, e.getMessage());
        }
    }
}