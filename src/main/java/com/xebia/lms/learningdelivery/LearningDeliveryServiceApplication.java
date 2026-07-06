package com.xebia.lms.learningdelivery;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * Xebia LMS — Learning Delivery Service.
 *
 * <p>Entry point for the Learning Delivery microservice, responsible for:
 * <ul>
 *   <li>Learning content hierarchy (course references, modules, lessons)</li>
 *   <li>Attachments and learning resources</li>
 *   <li>Lesson publication workflow (Draft → In Review → Published)</li>
 *   <li>Learner progress tracking</li>
 *   <li>Student notes and bookmarks</li>
 *   <li>Transactional outbox event publishing</li>
 * </ul>
 *
 * <p>This service does <strong>not</strong> perform authentication. The API Gateway
 * validates RS256 JWTs issued by the IAM Service before requests reach this service.
 * Spring Security is configured as a JWT resource server (trust, not issue).
 *
 * @see <a href="https://docs.xebia.com/lms/sdd/v2">SDD v2.0</a>
 */
@SpringBootApplication
@EnableJpaAuditing(auditorAwareRef = "auditorAware")
@EnableCaching
@EnableScheduling
@EnableFeignClients(basePackages = "com.xebia.lms.learningdelivery.infrastructure.integration.client")
public class LearningDeliveryServiceApplication {

    public static void main(String[] args) {
        SpringApplication.run(LearningDeliveryServiceApplication.class, args);
    }
}
