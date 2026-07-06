package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.StudentNoteJpaEntity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface StudentNoteJpaRepository extends JpaRepository<StudentNoteJpaEntity, UUID> {

    @Query("SELECT n FROM StudentNoteJpaEntity n WHERE n.id = :id AND n.deletedAt IS NULL")
    Optional<StudentNoteJpaEntity> findActiveById(@Param("id") UUID id);

    @Query("SELECT n FROM StudentNoteJpaEntity n " +
           "WHERE n.learnerId = :learnerId AND n.lesson.id = :lessonId AND n.deletedAt IS NULL " +
           "ORDER BY n.timestampSeconds ASC")
    Page<StudentNoteJpaEntity> findActiveByLearnerAndLesson(
            @Param("learnerId") UUID learnerId,
            @Param("lessonId") UUID lessonId,
            Pageable pageable);

    @Query("SELECT n FROM StudentNoteJpaEntity n " +
           "WHERE n.learnerId = :learnerId AND n.deletedAt IS NULL " +
           "ORDER BY n.createdAt DESC")
    Page<StudentNoteJpaEntity> findAllActiveByLearner(
            @Param("learnerId") UUID learnerId, Pageable pageable);
}
