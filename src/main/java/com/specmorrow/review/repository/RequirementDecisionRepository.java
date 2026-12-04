package com.specmorrow.review.repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import com.specmorrow.project.entity.Project;
import com.specmorrow.review.entity.RequirementDecision;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RequirementDecisionRepository extends JpaRepository<RequirementDecision, Long> {
    List<RequirementDecision> findAllByProjectAndRepositoryIdAndDeletedAtAfterOrderByIdDesc(Project project, long repositoryId, Instant now);

    List<RequirementDecision> findAllByProjectAndDeletedAtAfter(Project project, Instant now);

    Optional<RequirementDecision> findByProjectAndImportSourceAndImportKey(Project project, String importSource, String importKey);
}
