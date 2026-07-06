package com.xebia.lms.learningdelivery.infrastructure.cache;

import com.xebia.lms.learningdelivery.application.port.CachePort;
import com.xebia.lms.learningdelivery.constant.AppConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.cache.Cache;
import org.springframework.cache.CacheManager;
import org.springframework.stereotype.Component;

import java.util.Optional;
import java.util.UUID;

/**
 * Redis-backed implementation of {@link CachePort}.
 *
 * <p>Delegates to the Spring Cache abstraction backed by Redis
 * ({@link com.xebia.lms.learningdelivery.config.RedisConfig}).
 * TTLs are configured per cache name in {@link com.xebia.lms.learningdelivery.config.RedisConfig}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RedisCacheAdapter implements CachePort {

    private final CacheManager cacheManager;

    @Override
    public void putEnrollment(UUID learnerId, UUID courseId, boolean enrolled) {
        Cache cache = getCache(AppConstants.CACHE_ENROLLMENTS);
        if (cache != null) {
            cache.put(enrollmentKey(learnerId, courseId), enrolled);
            log.debug("Cached enrollment: learner={} course={} enrolled={}", learnerId, courseId, enrolled);
        }
    }

    @Override
    public Optional<Boolean> getEnrollment(UUID learnerId, UUID courseId) {
        Cache cache = getCache(AppConstants.CACHE_ENROLLMENTS);
        if (cache == null) return Optional.empty();
        Cache.ValueWrapper wrapper = cache.get(enrollmentKey(learnerId, courseId));
        if (wrapper == null) return Optional.empty();
        return Optional.ofNullable((Boolean) wrapper.get());
    }

    @Override
    public void evictEnrollment(UUID learnerId, UUID courseId) {
        Cache cache = getCache(AppConstants.CACHE_ENROLLMENTS);
        if (cache != null) {
            cache.evict(enrollmentKey(learnerId, courseId));
            log.debug("Evicted enrollment cache: learner={} course={}", learnerId, courseId);
        }
    }

    @Override
    public void evictContentTree(UUID courseReferenceId) {
        Cache cache = getCache(AppConstants.CACHE_CONTENT_TREE);
        if (cache != null) {
            cache.evict("course:" + courseReferenceId);
            log.debug("Evicted content tree cache: courseRef={}", courseReferenceId);
        }
    }

    @Override
    public void evictModule(UUID moduleId) {
        Cache cache = getCache(AppConstants.CACHE_MODULE);
        if (cache != null) {
            cache.evict(moduleId.toString());
            log.debug("Evicted module cache: moduleId={}", moduleId);
        }
    }

    @Override
    public void evictLesson(UUID lessonId) {
        Cache cache = getCache(AppConstants.CACHE_LESSON);
        if (cache != null) {
            cache.evict(lessonId.toString());
            log.debug("Evicted lesson cache: lessonId={}", lessonId);
        }
    }

    private Cache getCache(String name) {
        Cache cache = cacheManager.getCache(name);
        if (cache == null) {
            log.warn("Cache '{}' not found in CacheManager", name);
        }
        return cache;
    }

    private String enrollmentKey(UUID learnerId, UUID courseId) {
        return learnerId + ":" + courseId;
    }
}
