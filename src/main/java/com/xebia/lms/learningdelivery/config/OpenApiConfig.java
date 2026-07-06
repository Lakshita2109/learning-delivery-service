package com.xebia.lms.learningdelivery.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;

/**
 * OpenAPI / Swagger UI configuration.
 *
 * <p>Configures the JWT bearer authentication scheme so that Swagger UI
 * allows testers to supply a token and make authenticated requests.
 */
@Configuration
public class OpenApiConfig {

    @Value("${spring.application.name}")
    private String applicationName;

    private static final String SECURITY_SCHEME_NAME = "BearerAuth";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(new Info()
                        .title("Xebia LMS — Learning Delivery Service")
                        .description("""
                                Manages the learning content hierarchy (course references, modules, lessons),
                                attachments, learner progress, notes, bookmarks, and the lesson publication
                                workflow. Part of the Xebia LMS microservices platform (SDD v2.0).
                                """)
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Xebia Engineering — Platform Team")
                                .email("platform@xebia.com"))
                        .license(new License()
                                .name("Internal — Confidential")
                                .url("https://www.xebia.com")))
                .servers(List.of(
                        new Server().url("/").description("Current environment")))
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME,
                                new SecurityScheme()
                                        .name(SECURITY_SCHEME_NAME)
                                        .type(SecurityScheme.Type.HTTP)
                                        .scheme("bearer")
                                        .bearerFormat("JWT")
                                        .description(
                                                "RS256 JWT issued by the Xebia LMS IAM Service. "
                                                + "Obtain a token via POST /api/v1/auth/login.")));
    }
}
