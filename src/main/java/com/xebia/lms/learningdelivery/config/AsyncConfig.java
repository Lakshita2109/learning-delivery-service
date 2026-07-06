package com.xebia.lms.learningdelivery.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.concurrent.Executor;

/**
 * Async execution configuration.
 *
 * <p>With {@code spring.threads.virtual.enabled=true} (Java 21), Spring Boot
 * automatically uses virtual threads for {@code @Async} tasks. This executor
 * is a named fallback for components that explicitly reference it.
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    @Bean(name = "outboxRelayExecutor")
    public Executor outboxRelayExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(5);
        executor.setQueueCapacity(100);
        executor.setThreadNamePrefix("outbox-relay-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(30);
        executor.initialize();
        return executor;
    }
}
