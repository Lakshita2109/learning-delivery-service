package com.xebia.lms.learningdelivery.interfaces.mapper;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.AttachmentJpaEntity;
import com.xebia.lms.learningdelivery.interfaces.dto.response.AttachmentResponse;
import org.mapstruct.*;

/**
 * MapStruct mapper for {@link AttachmentJpaEntity} ↔ {@link AttachmentResponse}.
 *
 * <p>The {@code presignedUrl} field is never sourced from the entity
 * (which intentionally does not store signed URLs). It must be injected by the
 * use-case layer after calling {@link com.xebia.lms.learningdelivery.application.port.StoragePort}.
 */
@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface AttachmentMapper {

    @Mapping(target = "lessonId", source = "lesson.id")
    @Mapping(target = "presignedUrl", expression = "java(null)")
    @Mapping(target = "createdAt", source = "createdAt")
    AttachmentResponse toResponse(AttachmentJpaEntity entity);

    /** Maps with an explicit presigned URL. */
    default AttachmentResponse toResponse(AttachmentJpaEntity entity, String presignedUrl) {
        AttachmentResponse base = toResponse(entity);
        return new AttachmentResponse(
                base.id(), base.lessonId(), base.type(), base.title(),
                presignedUrl, base.fileSizeBytes(), base.mimeType(),
                base.displayOrder(), base.createdAt());
    }
}
