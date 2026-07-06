package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoRenditionJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

/**
 * Repository for {@link VideoRenditionJpaEntity}.
 */
@Repository
public interface VideoRenditionJpaRepository extends JpaRepository<VideoRenditionJpaEntity, UUID> {

    List<VideoRenditionJpaEntity> findByVideo_IdOrderByBandwidthBpsDesc(UUID videoId);
}
