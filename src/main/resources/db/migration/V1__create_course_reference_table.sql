-- ─────────────────────────────────────────────────────────────
-- V1: course_reference
-- Read-only cache of courses owned by Course Service.
-- This service never writes course business data; it only stores
-- a lightweight reference refreshed via event sync or on-demand fetch.
-- ─────────────────────────────────────────────────────────────

CREATE EXTENSION IF NOT EXISTS "uuid-ossp";
CREATE EXTENSION IF NOT EXISTS "pg_trgm";

CREATE TABLE course_reference (
    id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    external_course_id  UUID        NOT NULL,
    title_cache         VARCHAR(255) NOT NULL,
    slug_cache          VARCHAR(255) NOT NULL,
    is_published_cache  BOOLEAN     NOT NULL DEFAULT FALSE,
    last_synced_at      TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    deleted_at          TIMESTAMPTZ NULL
);

-- Only one active mapping per external course
CREATE UNIQUE INDEX uq_course_reference_external_id
    ON course_reference (external_course_id)
    WHERE deleted_at IS NULL;

COMMENT ON TABLE course_reference IS
    'Read-only cache of Course Service entities. '
    'Source of truth remains Course Service. '
    'Updated via CourseUnpublishedEvent or on-demand fetch.';
