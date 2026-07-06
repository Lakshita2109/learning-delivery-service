package com.xebia.lms.learningdelivery.interfaces.mapper;

import com.xebia.lms.learningdelivery.domain.video.VideoResolution;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ConversionJobJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.VideoRenditionJpaEntity;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ConversionJobStatusResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.VideoResponse;
import org.mapstruct.*;

import java.util.List;

/**
 * MapStruct mapper for video entities ↔ response DTOs.
 *
 * <p>Raw S3 keys and bucket names are intentionally excluded from all mapped
 * response types — they must NEVER be returned to any client.
 *
 * <p>The {@link VideoResolution} enum is converted to its human-readable label
 * (e.g. {@code "720p"}) via the {@code @Named("resolutionLabel")} method
 * to avoid ambiguity in the MapStruct type-matching algorithm.
 */
@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface VideoMapper {

    /**
     * Maps a {@link VideoJpaEntity} to {@link VideoResponse}.
     *
     * <p>The {@code renditions} list is mapped element-by-element via
     * {@link #toRenditionInfo(VideoRenditionJpaEntity)}.
     * S3 keys are excluded — they are not present in either the
     * entity-to-response path or the DTO definition.
     */
    @Mapping(target = "renditions",       source = "renditions")
    // The following source fields are deliberately excluded from the response
    // because raw S3 keys must never be returned to clients (SDD BR-G5).
    @Mapping(target = "id",               source = "id")
    @Mapping(target = "lessonId",         source = "lessonId")
    @Mapping(target = "originalFilename", source = "originalFilename")
    @Mapping(target = "mimeType",         source = "mimeType")
    @Mapping(target = "fileSizeBytes",    source = "fileSizeBytes")
    @Mapping(target = "durationSeconds",  source = "durationSeconds")
    @Mapping(target = "status",           source = "status")
    @Mapping(target = "createdAt",        source = "createdAt")
    @Mapping(target = "updatedAt",        source = "updatedAt")
    VideoResponse toResponse(VideoJpaEntity entity);

    /**
     * Maps one HLS rendition entity to its lightweight DTO.
     *
     * <p>{@code resolution} is converted from the {@link VideoResolution} enum
     * to a label string (e.g. {@code "720p"}) via the named qualifier method
     * to prevent MapStruct from emitting an ambiguous-mapping warning.
     */
    @Mapping(target = "resolution",   source = "resolution",   qualifiedByName = "resolutionLabel")
    @Mapping(target = "bandwidthBps", source = "bandwidthBps")
    @Mapping(target = "width",        source = "width")
    @Mapping(target = "height",       source = "height")
    VideoResponse.RenditionInfo toRenditionInfo(VideoRenditionJpaEntity rendition);

    @Named("resolutionLabel")
    default String resolutionLabel(VideoResolution resolution) {
        return resolution != null ? resolution.getLabel() : null;
    }

    /**
     * Maps a list of rendition entities; used implicitly by
     * {@link #toResponse(VideoJpaEntity)} when processing {@code renditions}.
     */
    List<VideoResponse.RenditionInfo> toRenditionInfoList(
            List<VideoRenditionJpaEntity> renditions);

    @Mapping(target = "jobId",   source = "id")
    @Mapping(target = "videoId", source = "video.id")
    ConversionJobStatusResponse toJobResponse(ConversionJobJpaEntity job);
}
