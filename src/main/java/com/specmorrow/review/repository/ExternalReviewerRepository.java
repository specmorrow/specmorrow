package com.specmorrow.review.repository;

import java.time.Instant;
import java.util.List;
import com.specmorrow.review.entity.ExternalReviewer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ExternalReviewerRepository extends JpaRepository<ExternalReviewer, Long> {
    List<ExternalReviewer> findAllBySourceAndDeletedAtAfter(String source, Instant now);
}
