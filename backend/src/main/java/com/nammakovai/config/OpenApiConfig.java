package com.nammakovai.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/** Title, description and the "Authorize" button of Swagger UI. */
@Configuration
public class OpenApiConfig {

    public static final String BEARER = "accessToken";

    @Bean
    OpenAPI nammaKovaiOpenApi() {
        return new OpenAPI()
                .info(new Info()
                        .title("namma kovai API")
                        .version("v1")
                        .description("Discover places, food, events and hackathons in Coimbatore."))
                .components(new Components().addSecuritySchemes(BEARER, new SecurityScheme()
                        .type(SecurityScheme.Type.HTTP)
                        .scheme("bearer")
                        .bearerFormat("JWT")
                        .description("Paste the accessToken from POST /api/v1/auth/login")));
    }
}
