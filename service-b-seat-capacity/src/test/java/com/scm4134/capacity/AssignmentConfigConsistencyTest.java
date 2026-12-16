package com.scm4134.capacity;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE, properties = "scm.grpc.port=0")
class AssignmentConfigConsistencyTest {

    @Autowired
    private CapacityProperties properties;

    @Test
    void initialCapacitiesMatchAssignmentConfigFile() throws IOException {
        JsonNode config = new ObjectMapper().readTree(Path.of("..", "assignment-config.json").toFile());
        Map<String, Integer> expected = new HashMap<>();
        config.get("initialCapacity").fields()
                .forEachRemaining(entry -> expected.put(entry.getKey(), entry.getValue().asInt()));

        assertEquals(expected, properties.initial());
        assertEquals(4154, properties.initial().get("4134-R1"));
        assertEquals(4159, properties.initial().get("4134-R2"));
        assertEquals(4164, properties.initial().get("4134-R3"));
    }
}