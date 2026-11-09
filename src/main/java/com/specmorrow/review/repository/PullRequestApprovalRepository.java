package com.specmorrow.review.repository;

import com.specmorrow.review.entity.PullRequestApproval;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface PullRequestApprovalRepository extends JpaRepository<PullRequestApproval, Long> {
    boolean existsByRepositoryIdAndPullRequestAndHeadSha(long repositoryId, long pullRequest, String headSha);
}
