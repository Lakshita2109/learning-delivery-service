package com.xebia.lms.learningdelivery.infrastructure.video;

import com.xebia.lms.learningdelivery.application.video.VideoConversionUseCase;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ConversionJobJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.repository.ConversionJobJpaRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Scheduled worker that polls the {@code conversion_job} table and drives
 * each job through the FFmpeg conversion pipeline.
 *
 * <p>Processes jobs sequentially to avoid overloading the CPU with concurrent
 * FFmpeg processes. In a production cluster with multiple pods, use a database
 * row-level lock ({@code SELECT FOR UPDATE SKIP LOCKED}) to safely distribute
 * work across workers — the native SQL queries here use {@code LIMIT 1} to ensure
 * a single pod processes one job per tick.
 *
 * <p>Scheduling is configurable via {@code app.video.conversion.worker-enabled}
 * and {@code app.video.conversion.worker-poll-interval-ms}.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VideoConversionWorker {

    private final ConversionJobJpaRepository conversionJobRepository;
    private final VideoConversionUseCase videoConversionUseCase;

    @Value("${app.video.conversion.worker-enabled:true}")
    private boolean enabled;

    @Scheduled(fixedDelayString = "${app.video.conversion.worker-poll-interval-ms:5000}")
    public void pollAndConvert() {
        if (!enabled) return;

        Instant now = Instant.now();

        // Check QUEUED jobs first
        List<ConversionJobJpaEntity> queued =
                conversionJobRepository.findQueuedBatch(now, 1);

        // Then FAILED jobs due for retry
        List<ConversionJobJpaEntity> retryable =
                conversionJobRepository.findRetryDue(now, 1);

        // Combine, prioritising queued over retry
        List<ConversionJobJpaEntity> toProcess = queued.isEmpty() ? retryable : queued;

        if (toProcess.isEmpty()) return;

        ConversionJobJpaEntity job = toProcess.get(0);
        log.info("VideoConversionWorker: picked up jobId={} videoId={}",
                job.getId(), job.getVideo().getId());

        try {
            videoConversionUseCase.processJob(job.getId());
        } catch (Exception ex) {
            // processJob handles its own failure states; this catch is a safety net
            log.error("VideoConversionWorker: unexpected error processing jobId={}: {}",
                    job.getId(), ex.getMessage(), ex);
        }
    }
}
