-- ─────────────────────────────────────────────────────────────
-- V3: lesson
-- Atomic unit of learning content. Owns the Draft→Published workflow.
-- ─────────────────────────────────────────────────────────────

CREATE TYPE lesson_workflow_status AS ENUM (
    'DRAFT',
    'IN_REVIEW',
    'REJECTED',
    'APPROVED_SCHEDULED',
    'PUBLISHED',
    'UNPUBLISHED'
);

CREATE TYPE lesson_type AS ENUM (
    'VIDEO',
    'DOCUMENT',
    'MIXED'
);

CREATE TABLE lesson (
    id                   UUID                  PRIMARY KEY DEFAULT gen_random_uuid(),
    module_id            UUID                  NOT NULL REFERENCES module(id),
    title                VARCHAR(255)          NOT NULL,
    description          TEXT,
    lesson_type          lesson_type           NOT NULL,
    display_order        INTEGER               NOT NULL,
    workflow_status      lesson_workflow_status NOT NULL DEFAULT 'DRAFT',
    scheduled_publish_at TIMESTAMPTZ           NULL,
    published_at         TIMESTAMPTZ           NULL,
    reviewer_comment     TEXT                  NULL,
    -- Nullable reference to a video asset managed by the Video Pipeline.
    -- No FK constraint: video pipeline is separately deployed.
    video_id             UUID                  NULL,
    created_at           TIMESTAMPTZ           NOT NULL DEFAULT now(),
    updated_at           TIMESTAMPTZ           NOT NULL DEFAULT now(),
    created_by           UUID                  NOT NULL,
    updated_by           UUID                  NOT NULL,
    version              INTEGER               NOT NULL DEFAULT 0,
    deleted_at           TIMESTAMPTZ           NULL,

    CONSTRAINT chk_lesson_order_nonneg CHECK (display_order >= 0),

    -- Scheduled publish requires APPROVED_SCHEDULED or PUBLISHED status
    CONSTRAINT chk_lesson_scheduled_requires_approved
        CHECK (
            scheduled_publish_at IS NULL
            OR workflow_status IN ('APPROVED_SCHEDULED', 'PUBLISHED')
        ),

    -- PUBLISHED lessons must always have a published_at timestamp
    CONSTRAINT chk_lesson_published_has_timestamp
        CHECK (
            workflow_status <> 'PUBLISHED'
            OR published_at IS NOT NULL
        )
);

CREATE INDEX idx_lesson_module
    ON lesson (module_id)
    WHERE deleted_at IS NULL;

CREATE UNIQUE INDEX uq_lesson_module_order
    ON lesson (module_id, display_order)
    WHERE deleted_at IS NULL;

-- Scheduler sweep: find lessons due for auto-publish
CREATE INDEX idx_lesson_scheduled_publish
    ON lesson (scheduled_publish_at)
    WHERE workflow_status = 'APPROVED_SCHEDULED'
      AND deleted_at IS NULL;

-- Learner browsing: only PUBLISHED, non-deleted lessons
CREATE INDEX idx_lesson_published
    ON lesson (module_id, display_order)
    WHERE workflow_status = 'PUBLISHED'
      AND deleted_at IS NULL;

COMMENT ON TABLE lesson IS
    'Atomic unit of learning content with a Draft→Published workflow. '
    'Learner-visible only when workflow_status = PUBLISHED. '
    'video_id is a soft reference to the Video Pipeline (no FK).';

COMMENT ON COLUMN lesson.reviewer_comment IS
    'Populated by Admin/Trainer reviewer on REJECTED transitions.';
