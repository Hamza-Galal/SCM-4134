package com.scm4134.enrolment.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI enrolmentOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Enrolment Service API (SCM-4134)")
                .version("1.0.0")
                .description("Training enrolments. Seat capacity is owned by the Seat Capacity Service (gRPC)."));
    }
}