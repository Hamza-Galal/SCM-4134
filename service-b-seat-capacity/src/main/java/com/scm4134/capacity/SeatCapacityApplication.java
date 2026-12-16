package com.scm4134.capacity;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(CapacityProperties.class)
public class SeatCapacityApplication {

    public static void main(String[] args) {
        SpringApplication.run(SeatCapacityApplication.class, args);
    }
}