package com.nammakovai.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Title and description shown at the top of Swagger UI. */
@Configuration
public class OpenApiConfig {

    @Bean
    OpenAPI nammaKovaiOpenApi() {
        return new OpenAPI().info(new Info()
                .title("Namma Kovai API")
                .version("v1")
                .description("Discover places, food, events and hackathons in Coimbatore."));
    }
}
