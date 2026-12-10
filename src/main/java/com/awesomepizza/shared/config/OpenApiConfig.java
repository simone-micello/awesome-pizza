package com.awesomepizza.shared.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class OpenApiConfig {

    public static final String BASIC_AUTH_SCHEME = "basicAuth";

    @Bean
    public OpenAPI awesomePizzaOpenApi() {
        return new OpenAPI()
                .components(new Components()
                        .addSecuritySchemes(BASIC_AUTH_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("basic")
                                .description("Kitchen staff authentication (PIZZAIOLO role)")))
                .info(new Info()
                        .title("Awesome Pizza API")
                        .description("Order placement, tracking, and single-pizzaiolo FIFO queue management API (Iteration 1)")
                        .version("1.0.0"));
    }
}
