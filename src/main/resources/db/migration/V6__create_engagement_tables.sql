-- ─────────────────────────────────────────────────────────────
-- V6: engagement tables
--   student_note  — timestamp-anchored text notes (per learner, per lesson)
--   bookmark      — timestamp-anchored navigation markers
-- ─────────────────────────────────────────────────────────────

CREATE TABLE student_note (
    id                UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    learner_id        UUID         NOT NULL,
    lesson_id         UUID         NOT NULL REFERENCES lesson(id),
    timestamp_seconds NUMERIC(10,3) NOT NULL DEFAULT 0,
    body              TEXT         NOT NULL,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at        TIMESTAMPTZ  NULL,

    CONSTRAINT chk_note_timestamp_nonneg
        CHECK (timestamp_seconds >= 0),
    CONSTRAINT chk_note_body_not_blank
        CHECK (length(trim(body)) > 0)
);

CREATE INDEX idx_note_learner_lesson
    ON student_note (learner_id, lesson_id)
    WHERE deleted_at IS NULL;

CREATE INDEX idx_note_lesson_timestamp
    ON student_note (lesson_id, timestamp_seconds)
    WHERE deleted_at IS NULL;

CREATE TABLE bookmark (
    id                UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    learner_id        UUID         NOT NULL,
    lesson_id         UUID         NOT NULL REFERENCES lesson(id),
    timestamp_seconds NUMERIC(10,3) NOT NULL,
    label             VARCHAR(255),
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    deleted_at        TIMESTAMPTZ  NULL,

    CONSTRAINT chk_bookmark_timestamp_nonneg
        CHECK (timestamp_seconds >= 0)
);

CREATE INDEX idx_bookmark_learner_lesson
    ON bookmark (learner_id, lesson_id)
    WHERE deleted_at IS NULL;

-- A learner may not have two active bookmarks at exactly the same timestamp
CREATE UNIQUE INDEX uq_bookmark_learner_lesson_timestamp
    ON bookmark (learner_id, lesson_id, timestamp_seconds)
    WHERE deleted_at IS NULL;

COMMENT ON TABLE student_note IS
    'Learner-private text notes anchored to a lesson timestamp. '
    'Soft-deleted so history is preserved.';

COMMENT ON TABLE bookmark IS
    'Lightweight navigation markers at a lesson timestamp. '
    'Re-bookmarking an exact timestamp after deleting is allowed (partial unique index).';
