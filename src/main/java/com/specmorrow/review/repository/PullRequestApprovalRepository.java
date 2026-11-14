package com.specmorrow.review.repository;

import java.util.Optional;

import com.specmorrow.project.entity.Project;
import com.specmorrow.review.entity.PullRequestApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PullRequestApprovalRepository extends JpaRepository<PullRequestApproval, Long> {
    boolean existsByRepositoryIdAndPullRequestAndHeadSha(long repositoryId, long pullRequest, String headSha);

    Optional<PullRequestApproval> findByProjectAndRepositoryIdAndPullRequestAndHeadSha(Project project, long repositoryId, long pullRequest, String headSha);
}
