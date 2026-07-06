package com.xebia.lms.learningdelivery.infrastructure.integration.client;

import feign.RequestInterceptor;
import feign.RequestTemplate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Bean;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

/**
 * Feign client configuration that propagates the caller's RS256 JWT to the Course Service.
 *
 * <p><strong>Intentionally NOT {@code @Configuration}-annotated</strong>: Feign-specific
 * config classes must not carry {@code @Configuration} or Spring component-scan picks
 * them up as global context beans. Without the annotation the config applies only to
 * the {@link EnrollmentClient} that declares {@code configuration = FeignClientConfig.class}.
 */
@Slf4j
public class FeignClientConfig {

    @Bean
    public RequestInterceptor jwtRequestInterceptor() {
        return new JwtPropagationInterceptor();
    }

    static class JwtPropagationInterceptor implements RequestInterceptor {
        @Override
        public void apply(RequestTemplate template) {
            Authentication auth =
                    SecurityContextHolder.getContext().getAuthentication();
            if (auth instanceof JwtAuthenticationToken jwtAuth) {
                template.header("Authorization",
                        "Bearer " + jwtAuth.getToken().getTokenValue());
            }
        }
    }
}
