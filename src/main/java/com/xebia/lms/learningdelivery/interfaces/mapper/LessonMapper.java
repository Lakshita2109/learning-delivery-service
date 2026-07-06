package com.xebia.lms.learningdelivery.interfaces.mapper;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.LessonJpaEntity;
import com.xebia.lms.learningdelivery.interfaces.dto.response.LessonResponse;
import org.mapstruct.*;

/**
 * MapStruct mapper for {@link LessonJpaEntity} ↔ {@link LessonResponse}.
 */
@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface LessonMapper {

    @Mapping(target = "moduleId", source = "module.id")
    @Mapping(target = "attachmentCount", expression = "java(0L)")
    LessonResponse toResponse(LessonJpaEntity entity);

    default LessonResponse toResponse(LessonJpaEntity entity, long attachmentCount) {
        LessonResponse base = toResponse(entity);
        return new LessonResponse(
                base.id(), base.moduleId(), base.title(), base.description(),
                base.lessonType(), base.displayOrder(), base.workflowStatus(),
                base.scheduledPublishAt(), base.publishedAt(), base.reviewerComment(),
                base.videoId(), attachmentCount, base.createdAt(), base.updatedAt());
    }
}
