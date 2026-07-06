package com.xebia.lms.learningdelivery.domain.shared;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.Instant;
import java.util.UUID;

/**
 * Base class for every auditable entity in this service.
 *
 * <p>Provides the cross-cutting audit fields mandated by the approved domain model:
 * {@code created_at}, {@code updated_at}, {@code created_by}, {@code updated_by},
 * {@code @Version} (optimistic locking), and {@code deleted_at} (soft delete).
 *
 * <p>Populated automatically via Spring Data's {@link AuditingEntityListener}.
 * The {@code createdBy} / {@code updatedBy} are populated by
 * {@link com.xebia.lms.learningdelivery.config.DatabaseConfig.SecurityAuditorAware}.
 */
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseAuditableEntity {

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @LastModifiedBy
    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    /** Optimistic locking version counter. JPA increments on every UPDATE. */
    @Version
    @Column(name = "version", nullable = false)
    private Integer version;

    /**
     * Soft-delete marker. {@code null} means the row is active;
     * a non-null timestamp means it was logically deleted.
     * Queries must filter {@code WHERE deleted_at IS NULL} for active rows.
     */
    @Column(name = "deleted_at")
    private Instant deletedAt;

    /** Returns {@code true} if this entity has been soft-deleted. */
    public boolean isDeleted() {
        return deletedAt != null;
    }

    /** Soft-deletes this entity by setting {@code deletedAt} to now. */
    public void softDelete() {
        this.deletedAt = Instant.now();
    }

    /** Restores a soft-deleted entity. */
    public void restore() {
        this.deletedAt = null;
    }
}
