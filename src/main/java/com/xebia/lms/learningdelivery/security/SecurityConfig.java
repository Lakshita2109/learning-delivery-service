package com.xebia.lms.learningdelivery.security;

import com.xebia.lms.learningdelivery.constant.AppConstants;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * Spring Security configuration for the Learning Delivery Service.
 *
 * <p>This service is a <strong>JWT resource server</strong>. It does not issue
 * tokens — authentication is the responsibility of the IAM Service (M01).
 * The API Gateway validates the RS256 JWT before forwarding requests, but this
 * service independently validates the signature via the IAM JWKS endpoint as a
 * defence-in-depth measure.
 *
 * <p>Session state is {@link SessionCreationPolicy#STATELESS} — no HTTP session
 * is ever created or used (SDD scaling requirement: shared-nothing stateless pods).
 *
 * <p>Method-level authorization ({@code @PreAuthorize}) is enabled via
 * {@link EnableMethodSecurity}. Role checks on individual endpoints are defined
 * in their respective controllers/use-cases.
 */
@Slf4j
@Configuration
@EnableWebSecurity
@EnableMethodSecurity(prePostEnabled = true)
public class SecurityConfig {

    @Value("${spring.security.oauth2.resourceserver.jwt.jwk-set-uri}")
    private String jwkSetUri;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            // Stateless API — CSRF not needed
            .csrf(AbstractHttpConfigurer::disable)

            // No HTTP session; identity travels via JWT on every request
            .sessionManagement(session ->
                session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

            .authorizeHttpRequests(auth -> auth
                // Public operational endpoints
                .requestMatchers("/actuator/health", "/actuator/info").permitAll()
                .requestMatchers("/actuator/prometheus").permitAll()

                // OpenAPI / Swagger UI (disabled in prod via springdoc.api-docs.enabled)
                .requestMatchers("/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()

                // All other requests require a valid JWT
                .anyRequest().authenticated()
            )

            // Configure as JWT resource server
            .oauth2ResourceServer(oauth2 -> oauth2
                .jwt(jwt -> jwt
                    .decoder(jwtDecoder())
                    .jwtAuthenticationConverter(jwtAuthenticationConverter())
                )
            );

        return http.build();
    }

    /**
     * JWT decoder backed by the IAM Service JWKS endpoint.
     * Validates RS256 signatures; caches the JWKS for performance.
     */
    @Bean
    public JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withJwkSetUri(jwkSetUri).build();
    }

    /**
     * Converts JWT claims to Spring Security {@link org.springframework.security.core.GrantedAuthority}s.
     *
     * <p>Reads the {@code role} claim and prefixes with {@code ROLE_} so that
     * {@code @PreAuthorize("hasRole('ADMIN')")} works as expected.
     */
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter grantedAuthoritiesConverter =
                new JwtGrantedAuthoritiesConverter();
        grantedAuthoritiesConverter.setAuthoritiesClaimName(AppConstants.CLAIM_ROLE);
        grantedAuthoritiesConverter.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(grantedAuthoritiesConverter);
        return converter;
    }
}
