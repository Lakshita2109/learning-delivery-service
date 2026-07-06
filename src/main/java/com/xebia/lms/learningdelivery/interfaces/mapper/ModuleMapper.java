package com.xebia.lms.learningdelivery.interfaces.mapper;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.ModuleJpaEntity;
import com.xebia.lms.learningdelivery.interfaces.dto.response.ModuleResponse;
import org.mapstruct.*;

/**
 * MapStruct mapper for {@link ModuleJpaEntity} ↔ {@link ModuleResponse}.
 *
 * <p>The {@code lessonCount} field is not stored on the entity and must be
 * supplied by the caller (use case layer) after a separate count query.
 * It is mapped via a dedicated overloaded method rather than an automatic
 * field mapping to keep the intent explicit.
 */
@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface ModuleMapper {

    @Mapping(target = "courseReferenceId", source = "courseReference.id")
    @Mapping(target = "lessonCount", expression = "java(0L)")
    ModuleResponse toResponse(ModuleJpaEntity entity);

    /** Maps with an explicit lesson count (avoids extra lazy-load on listing). */
    default ModuleResponse toResponse(ModuleJpaEntity entity, long lessonCount) {
        ModuleResponse base = toResponse(entity);
        return new ModuleResponse(
                base.id(), base.courseReferenceId(), base.title(), base.description(),
                base.displayOrder(), lessonCount, base.createdAt(), base.updatedAt());
    }
}
