package com.xebia.lms.learningdelivery.interfaces.mapper;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseReferenceJpaEntity;
import com.xebia.lms.learningdelivery.interfaces.dto.response.CourseReferenceResponse;
import org.mapstruct.*;

/**
 * MapStruct mapper for {@link CourseReferenceJpaEntity} ↔ {@link CourseReferenceResponse}.
 */
@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface CourseReferenceMapper {

    @Mapping(target = "moduleCount", expression = "java(0L)")
    CourseReferenceResponse toResponse(CourseReferenceJpaEntity entity);

    default CourseReferenceResponse toResponse(CourseReferenceJpaEntity entity, long moduleCount) {
        CourseReferenceResponse base = toResponse(entity);
        return new CourseReferenceResponse(
                base.id(), base.externalCourseId(), base.titleCache(), base.slugCache(),
                base.publishedCache(), base.lastSyncedAt(), moduleCount);
    }
}
