-- ─────────────────────────────────────────────────────────────
-- V7: cross-cutting tables
--   outbox          — Transactional Outbox (SDD LLD §3.2)
--   idempotency_key — Request idempotency (SDD LLD §3.6)
--   audit_log       — Workflow-significant event log
-- ─────────────────────────────────────────────────────────────

-- outbox: every domain event is written here in the same
-- transaction as the business state change it describes.
CREATE TYPE outbox_status AS ENUM ('PENDING', 'SENT', 'FAILED', 'DEAD');

CREATE TABLE outbox (
    outbox_id         UUID           PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_type    VARCHAR(64)    NOT NULL,
    aggregate_id      UUID           NOT NULL,
    event_type        VARCHAR(96)    NOT NULL,
    payload           JSONB          NOT NULL,
    idempotency_key   VARCHAR(120)   NOT NULL,
    status            outbox_status  NOT NULL DEFAULT 'PENDING',
    attempts          INTEGER        NOT NULL DEFAULT 0,
    next_attempt_at   TIMESTAMPTZ,
    created_at        TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ    NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uq_outbox_idempotency_key
    ON outbox (idempotency_key);

-- Relay worker polling query
CREATE INDEX idx_outbox_pending
    ON outbox (created_at)
    WHERE status = 'PENDING';

-- Retry scheduling
CREATE INDEX idx_outbox_retry_due
    ON outbox (next_attempt_at)
    WHERE status = 'FAILED';

CREATE INDEX idx_outbox_aggregate
    ON outbox (aggregate_type, aggregate_id);

-- idempotency_key: short-lived cache of request fingerprints.
-- Prevents duplicate processing of retried unsafe HTTP operations.
CREATE TABLE idempotency_key (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    idempotency_key  VARCHAR(120) NOT NULL,
    request_hash     CHAR(64)     NOT NULL,
    response_status  INTEGER,
    response_body    JSONB,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    expires_at       TIMESTAMPTZ  NOT NULL
);

CREATE UNIQUE INDEX uq_idempotency_key
    ON idempotency_key (idempotency_key);

CREATE INDEX idx_idempotency_expiry
    ON idempotency_key (expires_at);

-- audit_log: polymorphic, workflow-significant event log.
-- Not a field-level audit trail; updated_by per-row covers the last-change detail.
CREATE TYPE audit_action AS ENUM (
    'PUBLISHED',
    'UNPUBLISHED',
    'SUBMITTED_FOR_REVIEW',
    'APPROVED',
    'REJECTED',
    'SOFT_DELETED',
    'RESTORED',
    'DLQ_REPLAYED'
);

CREATE TABLE audit_log (
    id          BIGSERIAL    PRIMARY KEY,
    entity_type VARCHAR(64)  NOT NULL,
    entity_id   UUID         NOT NULL,
    action      audit_action NOT NULL,
    actor_id    UUID         NOT NULL,
    metadata    JSONB,
    occurred_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_audit_entity
    ON audit_log (entity_type, entity_id, occurred_at);

CREATE INDEX idx_audit_actor
    ON audit_log (actor_id, occurred_at);

COMMENT ON TABLE outbox IS
    'Transactional Outbox (SDD LLD §3.2). '
    'Written in the same DB transaction as the business event. '
    'OutboxRelayWorker delivers rows to the event bus asynchronously.';

COMMENT ON TABLE idempotency_key IS
    'Short-lived request fingerprints for Idempotency-Key header support (SDD LLD §3.6). '
    'Rows are purged by IdempotencyKeyCleanupJob after expires_at.';

COMMENT ON TABLE audit_log IS
    'Append-only log of workflow-significant actions in this service. '
    'Covers publish, review, approval, deletion — not field-level changes.';
