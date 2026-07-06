package com.xebia.lms.learningdelivery.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.validation.beanvalidation.MethodValidationPostProcessor;

/**
 * Enables method-level validation ({@code @Validated} on service/component
 * parameters), in addition to the request-body validation Spring MVC
 * already performs via {@code @Valid}. Reusable custom constraints live in
 * the {@code validation} package.
 */
@Configuration
public class ValidationConfig {

    @Bean
    public MethodValidationPostProcessor methodValidationPostProcessor() {
        return new MethodValidationPostProcessor();
    }
}
