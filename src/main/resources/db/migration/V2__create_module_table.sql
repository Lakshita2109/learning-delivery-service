-- ─────────────────────────────────────────────────────────────
-- V2: module
-- Logical grouping of lessons within a course reference.
-- ─────────────────────────────────────────────────────────────

CREATE TABLE module (
    id                  UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    course_reference_id UUID         NOT NULL REFERENCES course_reference(id),
    title               VARCHAR(255) NOT NULL,
    description         TEXT,
    display_order       INTEGER      NOT NULL,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by          UUID         NOT NULL,
    updated_by          UUID         NOT NULL,
    version             INTEGER      NOT NULL DEFAULT 0,
    deleted_at          TIMESTAMPTZ  NULL,

    CONSTRAINT chk_module_order_nonneg CHECK (display_order >= 0)
);

-- Fast lookup of active modules per course
CREATE INDEX idx_module_course_ref
    ON module (course_reference_id)
    WHERE deleted_at IS NULL;

-- No two active modules in the same course may share an order position
CREATE UNIQUE INDEX uq_module_course_order
    ON module (course_reference_id, display_order)
    WHERE deleted_at IS NULL;

COMMENT ON TABLE module IS
    'Logical grouping of lessons within a course. '
    'display_order is unique per course among active rows.';
