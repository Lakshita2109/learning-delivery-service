-- ─────────────────────────────────────────────────────────────
-- V8: Video Pipeline
--   video            — tracks an uploaded video and its HLS conversion state
--   video_rendition  — individual HLS quality variants for a video
--   conversion_job   — manages async FFmpeg conversion lifecycle
-- ─────────────────────────────────────────────────────────────

CREATE TYPE video_status AS ENUM (
    'PENDING',      -- Trainer initiated upload, awaiting file
    'PROCESSING',   -- FFmpeg conversion in progress
    'READY',        -- HLS output available for streaming
    'FAILED'        -- Conversion exhausted all retries
);

CREATE TYPE video_resolution AS ENUM (
    'P360',
    'P480',
    'P720',
    'P1080'
);

CREATE TYPE conversion_job_status AS ENUM (
    'QUEUED',       -- Waiting for a worker to pick it up
    'PROCESSING',   -- Worker is executing FFmpeg
    'COMPLETED',    -- HLS successfully generated and uploaded
    'FAILED',       -- This attempt failed; may be retried
    'DEAD_LETTER'   -- All retries exhausted
);

-- video: one row per lesson video asset
CREATE TABLE video (
    id                   UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id            UUID         NOT NULL,   -- soft ref to lesson.id — no FK
    original_s3_bucket   VARCHAR(255) NOT NULL,
    original_s3_key      VARCHAR(1024) NOT NULL,
    hls_s3_prefix        VARCHAR(1024),           -- null until conversion completes
    original_filename    VARCHAR(512) NOT NULL,
    mime_type            VARCHAR(128) NOT NULL,
    file_size_bytes      BIGINT       NOT NULL,
    duration_seconds     NUMERIC(12,3),           -- populated post-conversion
    status               video_status NOT NULL DEFAULT 'PENDING',
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by           UUID         NOT NULL,
    updated_by           UUID         NOT NULL,
    version              INTEGER      NOT NULL DEFAULT 0,

    CONSTRAINT chk_video_file_size_positive CHECK (file_size_bytes > 0)
);

-- Each video has one row per HLS quality level once conversion completes
CREATE INDEX idx_video_lesson      ON video (lesson_id);
CREATE INDEX idx_video_status      ON video (status);
CREATE UNIQUE INDEX uq_video_lesson ON video (lesson_id)
    WHERE status <> 'FAILED';   -- one active video per lesson

-- video_rendition: per-quality metadata after conversion
CREATE TABLE video_rendition (
    id               UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    video_id         UUID            NOT NULL REFERENCES video(id),
    resolution       video_resolution NOT NULL,
    playlist_s3_key  VARCHAR(1024)   NOT NULL,
    bandwidth_bps    INTEGER         NOT NULL,
    width            INTEGER         NOT NULL,
    height           INTEGER         NOT NULL,

    CONSTRAINT chk_rendition_bandwidth_positive CHECK (bandwidth_bps > 0),
    CONSTRAINT chk_rendition_dimensions_positive CHECK (width > 0 AND height > 0),
    UNIQUE (video_id, resolution)
);

CREATE INDEX idx_rendition_video ON video_rendition (video_id);

-- conversion_job: async FFmpeg job lifecycle per video
CREATE TABLE conversion_job (
    id               UUID                  PRIMARY KEY DEFAULT gen_random_uuid(),
    video_id         UUID                  NOT NULL REFERENCES video(id),
    status           conversion_job_status NOT NULL DEFAULT 'QUEUED',
    attempts         INTEGER               NOT NULL DEFAULT 0,
    error_message    TEXT,
    started_at       TIMESTAMPTZ,
    completed_at     TIMESTAMPTZ,
    next_attempt_at  TIMESTAMPTZ,
    created_at       TIMESTAMPTZ           NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ           NOT NULL DEFAULT now(),

    CONSTRAINT chk_conversion_job_attempts_nonneg CHECK (attempts >= 0),
    UNIQUE (video_id)   -- one active conversion job per video
);

CREATE INDEX idx_conv_job_status      ON conversion_job (status);
CREATE INDEX idx_conv_job_retry_due   ON conversion_job (next_attempt_at)
    WHERE status = 'FAILED';
CREATE INDEX idx_conv_job_queued      ON conversion_job (created_at)
    WHERE status = 'QUEUED';

COMMENT ON TABLE video IS
    'Tracks a trainer-uploaded video asset and its HLS conversion lifecycle. '
    'lesson_id is a soft reference (no FK): this service stores only the UUID. '
    'Raw original files are never exposed to learners (SDD BR-G5).';

COMMENT ON TABLE video_rendition IS
    'Per-quality HLS variant created during FFmpeg conversion. '
    'playlist_s3_key points to the variant .m3u8 in the private S3 bucket.';

COMMENT ON TABLE conversion_job IS
    'Async FFmpeg job state machine: QUEUED → PROCESSING → COMPLETED (or FAILED → DEAD_LETTER). '
    'One job per video; recreated on manual re-trigger by admin.';
