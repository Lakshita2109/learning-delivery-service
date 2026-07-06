package com.xebia.lms.learningdelivery.infrastructure.persistence.repository;

import com.xebia.lms.learningdelivery.infrastructure.persistence.entity.CourseCompletionJpaEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface CourseCompletionJpaRepository extends JpaRepository<CourseCompletionJpaEntity, UUID> {

    Optional<CourseCompletionJpaEntity> findByLearnerIdAndCourseReferenceId(
            UUID learnerId, UUID courseReferenceId);

    boolean existsByLearnerIdAndCourseReferenceId(UUID learnerId, UUID courseReferenceId);

    List<CourseCompletionJpaEntity> findByLearnerId(UUID learnerId);
}
