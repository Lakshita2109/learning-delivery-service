package com.xebia.lms.learningdelivery.config;

import com.fasterxml.jackson.annotation.JsonTypeInfo;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.serializer.GenericJackson2JsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext;
import org.springframework.data.redis.serializer.StringRedisSerializer;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;

import static com.xebia.lms.learningdelivery.constant.AppConstants.*;

/**
 * Redis configuration.
 *
 * <p>Configures Spring Cache with Redis as the backing store.
 * Per-cache TTLs are defined here to match the enrollment check
 * and content-tree caching strategy (Architecture doc §14).
 *
 * <p>Redis is used for:
 * <ul>
 *   <li>Enrollment check results (short TTL — invalidated by EnrollmentRevokedEvent)</li>
 *   <li>Published content-tree reads (longer TTL — invalidated on publish/unpublish)</li>
 *   <li>Idempotency key bookkeeping (see {@link com.xebia.lms.learningdelivery.infrastructure.persistence.repository.IdempotencyKeyJpaRepository})</li>
 * </ul>
 */
@Configuration
@EnableCaching
public class RedisConfig {

    @Bean
    public RedisTemplate<String, Object> redisTemplate(RedisConnectionFactory factory) {
        RedisTemplate<String, Object> template = new RedisTemplate<>();
        template.setConnectionFactory(factory);
        template.setKeySerializer(new StringRedisSerializer());
        template.setHashKeySerializer(new StringRedisSerializer());
        template.setValueSerializer(new GenericJackson2JsonRedisSerializer(redisObjectMapper()));
        template.setHashValueSerializer(new GenericJackson2JsonRedisSerializer(redisObjectMapper()));
        template.afterPropertiesSet();
        return template;
    }

    @Bean
    public RedisCacheManager cacheManager(RedisConnectionFactory factory) {
        RedisCacheConfiguration defaultConfig = RedisCacheConfiguration
                .defaultCacheConfig()
                .entryTtl(Duration.ofMinutes(5))
                .serializeKeysWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new StringRedisSerializer()))
                .serializeValuesWith(RedisSerializationContext.SerializationPair
                        .fromSerializer(new GenericJackson2JsonRedisSerializer(redisObjectMapper())))
                .disableCachingNullValues();

        Map<String, RedisCacheConfiguration> cacheConfigs = new HashMap<>();

        // Enrollment checks: 2 minutes — matches app.enrollment.cache-ttl-seconds
        cacheConfigs.put(CACHE_ENROLLMENTS,
                defaultConfig.entryTtl(Duration.ofMinutes(2)));

        // Content tree: 10 minutes — invalidated by publish events
        cacheConfigs.put(CACHE_CONTENT_TREE,
                defaultConfig.entryTtl(Duration.ofMinutes(10)));

        // Individual lesson/module: 5 minutes
        cacheConfigs.put(CACHE_LESSON,
                defaultConfig.entryTtl(Duration.ofMinutes(5)));
        cacheConfigs.put(CACHE_MODULE,
                defaultConfig.entryTtl(Duration.ofMinutes(5)));

        return RedisCacheManager.builder(factory)
                .cacheDefaults(defaultConfig)
                .withInitialCacheConfigurations(cacheConfigs)
                .transactionAware()
                .build();
    }

    /** Jackson ObjectMapper configured for Redis serialization with type information. */
    private ObjectMapper redisObjectMapper() {
        ObjectMapper mapper = new ObjectMapper();
        mapper.registerModule(new JavaTimeModule());
        mapper.disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);
        // Include type info so polymorphic types deserialise correctly from Redis
        mapper.activateDefaultTyping(
                mapper.getPolymorphicTypeValidator(),
                ObjectMapper.DefaultTyping.NON_FINAL,
                JsonTypeInfo.As.PROPERTY);
        return mapper;
    }
}
