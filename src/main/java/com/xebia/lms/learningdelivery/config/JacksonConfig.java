package com.xebia.lms.learningdelivery.config;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.TimeZone;

/**
 * JSON serialization conventions, applied platform-wide consistency:
 * ISO-8601 timestamps (never epoch millis), UTC-normalized (every
 * timestamp in this system is stored/transmitted in UTC per
 * BRD BR-G7: "All timestamps are stored in UTC; time zones are applied
 * at the edges"), and unknown-property tolerance so additive,
 * backward-compatible payload changes from upstream services never break
 * deserialization here.
 */
@Configuration
public class JacksonConfig {

    @Bean
    public Jackson2ObjectMapperBuilderCustomizer jacksonCustomizer() {
        return builder -> builder
                .modules(new JavaTimeModule())
                .featuresToDisable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .featuresToDisable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)
                .timeZone(TimeZone.getTimeZone("UTC"));
    }
}
