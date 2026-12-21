package com.nammakovai.submission;

import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SubmissionRepository extends JpaRepository<Submission, Long> {

    long countByUserIdAndStatus(Long userId, SubmissionStatus status);

    @EntityGraph(attributePaths = {"targetPlace", "targetEvent"})
    List<Submission> findByUserIdOrderByCreatedAtDescIdDesc(Long userId);

    @EntityGraph(attributePaths = {"targetPlace", "targetEvent"})
    Page<Submission> findByStatus(SubmissionStatus status, Pageable page);
}
