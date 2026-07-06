-- ─────────────────────────────────────────────────────────────
-- V5: progress tracking tables
--   watch_progress     — per-learner, per-lesson position/percentage
--   lesson_completion  — discrete completion event
--   module_completion  — roll-up when all lessons in module are done
--   course_completion  — roll-up when all modules in course are done
-- ─────────────────────────────────────────────────────────────

-- watch_progress: high-frequency UPSERT target; minimal columns
CREATE TABLE watch_progress (
    id                    UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    learner_id            UUID         NOT NULL,   -- external identity (IAM), no FK
    lesson_id             UUID         NOT NULL REFERENCES lesson(id),
    last_position_seconds NUMERIC(10,3) NOT NULL DEFAULT 0,
    duration_seconds      NUMERIC(10,3),
    percentage_watched    NUMERIC(5,2)  NOT NULL DEFAULT 0,
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT chk_watch_progress_position_nonneg
        CHECK (last_position_seconds >= 0),
    CONSTRAINT chk_watch_progress_pct_bounds
        CHECK (percentage_watched BETWEEN 0 AND 100)
);

-- Point lookup for resume (the hot-path read)
CREATE UNIQUE INDEX uq_watch_progress_learner_lesson
    ON watch_progress (learner_id, lesson_id);

CREATE INDEX idx_watch_progress_learner
    ON watch_progress (learner_id);

-- lesson_completion: append-mostly, one row per learner per lesson
CREATE TABLE lesson_completion (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    learner_id   UUID        NOT NULL,
    lesson_id    UUID        NOT NULL REFERENCES lesson(id),
    completed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_lesson_completion_learner_lesson
    ON lesson_completion (learner_id, lesson_id);

CREATE INDEX idx_lesson_completion_learner
    ON lesson_completion (learner_id);

-- module_completion: roll-up, computed when all lessons in module complete
CREATE TABLE module_completion (
    id           UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    learner_id   UUID        NOT NULL,
    module_id    UUID        NOT NULL REFERENCES module(id),
    completed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_module_completion_learner_module
    ON module_completion (learner_id, module_id);

-- course_completion: top-level roll-up
CREATE TABLE course_completion (
    id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    learner_id          UUID        NOT NULL,
    course_reference_id UUID        NOT NULL REFERENCES course_reference(id),
    completed_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_course_completion_learner_course
    ON course_completion (learner_id, course_reference_id);

COMMENT ON TABLE watch_progress IS
    'Per-learner, per-lesson progress. Upserted on every progress ping. '
    'No audit fields: always written by the learner, single-writer per row.';

COMMENT ON TABLE lesson_completion IS
    'Immutable record created when a learner crosses the completion threshold.';

COMMENT ON TABLE course_completion IS
    'Created when all module_completions for a course exist for a learner.';
