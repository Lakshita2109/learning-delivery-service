package com.xebia.lms.learningdelivery.infrastructure.scheduler;

import com.xebia.lms.learningdelivery.application.content.LessonWorkflowUseCase;
import com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.LessonJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

/**
 * Scheduler that auto-publishes {@code APPROVED_SCHEDULED} lessons when
 * their {@code scheduled_publish_at} timestamp has elapsed.
 *
 * <p>Runs on a configurable cron expression (default: every minute).
 * Each publish transition writes a {@code LessonPublishedEvent} to the outbox
 * in the same transaction (Transactional Outbox pattern).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PublishSchedulerJob {

    private final LessonJpaRepository lessonRepository;
    private final LessonWorkflowUseCase lessonWorkflowUseCase;

    @Value("${app.scheduler.publish.enabled:true}")
    private boolean enabled;

    @Scheduled(cron = "${app.scheduler.publish.cron:0 * * * * *}")
    @Transactional
    public void autoPublishScheduledLessons() {
        if (!enabled) return;

        List<LessonJpaEntity> dueForPublish =
                lessonRepository.findDueForScheduledPublish(
                        Instant.now(),
                        com.xebia.lms.learningdelivery.domain.content.LessonWorkflowStatus.APPROVED_SCHEDULED);

        if (dueForPublish.isEmpty()) return;

        log.info("PublishSchedulerJob: found {} lesson(s) due for auto-publish",
                 dueForPublish.size());

        for (LessonJpaEntity lesson : dueForPublish) {
            try {
                lessonWorkflowUseCase.autoPublishScheduled(lesson.getId());
                log.info("Auto-published lesson: id={} title='{}'",
                         lesson.getId(), lesson.getTitle());
            } catch (Exception ex) {
                log.error("Failed to auto-publish lesson: id={} error={}",
                          lesson.getId(), ex.getMessage(), ex);
                // Continue processing remaining lessons
            }
        }
    }
}
