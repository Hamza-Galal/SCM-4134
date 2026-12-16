package com.scm4134.capacity;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.Map;

@ConfigurationProperties(prefix = "scm.capacity")
public record CapacityProperties(Map<String, Integer> initial) {
}