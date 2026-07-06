package com.xebia.lms.learningdelivery.interfaces.mapper;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.WatchProgressJpaEntity;
import com.xebia.lms.learningdelivery.interfaces.dto.response.WatchProgressResponse;
import org.mapstruct.*;

/**
 * MapStruct mapper for progress entities.
 */
@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface ProgressMapper {

    @Mapping(target = "lessonId", source = "lesson.id")
    @Mapping(target = "completed", expression = "java(false)")
    WatchProgressResponse toResponse(WatchProgressJpaEntity entity);

    default WatchProgressResponse toResponse(WatchProgressJpaEntity entity, boolean completed) {
        WatchProgressResponse base = toResponse(entity);
        return new WatchProgressResponse(
                base.lessonId(), base.lastPositionSeconds(), base.durationSeconds(),
                base.percentageWatched(), completed, base.updatedAt());
    }
}
