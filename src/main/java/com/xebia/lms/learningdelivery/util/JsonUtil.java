package com.xebia.lms.learningdelivery.util;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Thin wrapper around Jackson's {@link ObjectMapper} for serialising event
 * payloads destined for the outbox table.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class JsonUtil {

    private final ObjectMapper objectMapper;

    /**
     * Serialises an object to a JSON string.
     *
     * @param value the object to serialise
     * @return JSON string representation
     * @throws IllegalArgumentException if serialisation fails
     */
    public String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(
                    "Failed to serialise object to JSON: " + value.getClass().getSimpleName(), e);
        }
    }

    /**
     * Deserialises a JSON string to the specified type.
     *
     * @param json  the JSON string
     * @param clazz the target type
     * @param <T>   type parameter
     * @return the deserialised object
     */
    public <T> T fromJson(String json, Class<T> clazz) {
        try {
            return objectMapper.readValue(json, clazz);
        } catch (JsonProcessingException e) {
            throw new IllegalArgumentException(
                    "Failed to deserialise JSON to " + clazz.getSimpleName(), e);
        }
    }
}
