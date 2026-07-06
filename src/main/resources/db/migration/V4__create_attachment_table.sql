-- ─────────────────────────────────────────────────────────────
-- V4: attachment
-- Non-video learning resources (PDF, slides, documents) attached
-- to a lesson and stored in AWS S3.
-- ─────────────────────────────────────────────────────────────

CREATE TYPE attachment_type AS ENUM (
    'PDF',
    'SLIDE',
    'DOCUMENT',
    'OTHER'
);

CREATE TABLE attachment (
    id              UUID            PRIMARY KEY DEFAULT gen_random_uuid(),
    lesson_id       UUID            NOT NULL REFERENCES lesson(id),
    type            attachment_type NOT NULL,
    title           VARCHAR(255)    NOT NULL,
    -- S3 bucket and key stored separately to maintain bucket-agnostic queries
    s3_bucket       VARCHAR(255)    NOT NULL,
    s3_key          VARCHAR(1024)   NOT NULL,
    file_size_bytes BIGINT,
    mime_type       VARCHAR(128),
    display_order   INTEGER         NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    updated_at      TIMESTAMPTZ     NOT NULL DEFAULT now(),
    created_by      UUID            NOT NULL,
    updated_by      UUID            NOT NULL,
    version         INTEGER         NOT NULL DEFAULT 0,
    deleted_at      TIMESTAMPTZ     NULL,

    CONSTRAINT chk_attachment_size_positive
        CHECK (file_size_bytes IS NULL OR file_size_bytes > 0)
);

CREATE INDEX idx_attachment_lesson
    ON attachment (lesson_id)
    WHERE deleted_at IS NULL;

COMMENT ON TABLE attachment IS
    'Non-video lesson resources stored in private AWS S3. '
    'Accessed only via short-lived presigned GET URLs (SDD BR-G5).';

COMMENT ON COLUMN attachment.s3_key IS
    'S3 object key — never exposed directly to learners. '
    'A presigned URL is generated at request time with a short TTL.';
