package com.xebia.lms.learningdelivery.interfaces.mapper;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.BookmarkJpaEntity;
import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.StudentNoteJpaEntity;
import com.xebia.lms.learningdelivery.interfaces.dto.response.BookmarkResponse;
import com.xebia.lms.learningdelivery.interfaces.dto.response.NoteResponse;
import org.mapstruct.*;

/**
 * MapStruct mapper for engagement entities (notes and bookmarks).
 */
@Mapper(componentModel = "spring",
        nullValuePropertyMappingStrategy = NullValuePropertyMappingStrategy.IGNORE)
public interface EngagementMapper {

    @Mapping(target = "lessonId", source = "lesson.id")
    NoteResponse toNoteResponse(StudentNoteJpaEntity entity);

    @Mapping(target = "lessonId", source = "lesson.id")
    BookmarkResponse toBookmarkResponse(BookmarkJpaEntity entity);
}
