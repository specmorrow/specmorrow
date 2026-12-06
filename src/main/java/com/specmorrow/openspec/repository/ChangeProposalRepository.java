package com.specmorrow.openspec.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import com.specmorrow.openspec.entity.ChangeProposal;
import com.specmorrow.project.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ChangeProposalRepository extends JpaRepository<ChangeProposal, Long> {
    boolean existsByRepositoryIdAndPullRequest(long repositoryId, long pullRequest);

    Optional<ChangeProposal> findFirstByProjectAndNameOrderByIdAsc(Project project, String name);

    Optional<ChangeProposal> findByProjectAndNameAndContentHash(Project project, String name, String contentHash);

    List<ChangeProposal> findAllByThreadIdInAndPullRequestIsNotNullOrderByIdAsc(Collection<Long> threadIds);
}
