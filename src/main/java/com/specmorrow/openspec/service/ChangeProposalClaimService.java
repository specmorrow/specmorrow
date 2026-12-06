package com.specmorrow.openspec.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import com.specmorrow.openspec.entity.ChangeProposal;
import com.specmorrow.openspec.repository.ChangeProposalRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Claims a change proposal before GitHub is called, in short transactions of their own (SP-K-0013, design D9). */
@Service
@Transactional
@RequiredArgsConstructor
public class ChangeProposalClaimService {
    /** A claim without a pull request this old is taken to belong to a crashed attempt and may be replaced. */
    static final Duration STALE = Duration.ofMinutes(5);

    private final ChangeProposalRepository proposals;
    private final ProjectRepository projects;

    public enum Status { CLAIMED, EXISTING, IN_PROGRESS, NAME_IN_USE }

    /** {@code claim} is set when CLAIMED; {@code pullRequest} when EXISTING or NAME_IN_USE and known. */
    public record Claim(Status status, Long claim, Long pullRequest) { }

    public Claim claim(final long projectId, final long repositoryId, final String name, final String hash, final String requester,
            final Long threadId) {
        final Project project = projects.getReferenceById(projectId);
        final Optional<ChangeProposal> same = proposals.findByProjectAndNameAndContentHash(project, name, hash);
        if (same.isPresent()) {
            final ChangeProposal row = same.get();
            if (row.getPullRequest() != null) {
                return new Claim(Status.EXISTING, null, row.getPullRequest());
            }
            if (row.getCreatedAt().isAfter(Instant.now().minus(STALE))) {
                return new Claim(Status.IN_PROGRESS, null, null);
            }
            proposals.delete(row);
            proposals.flush();
        }
        final Optional<ChangeProposal> other = proposals.findFirstByProjectAndNameOrderByIdAsc(project, name);
        if (other.isPresent()) {
            return new Claim(Status.NAME_IN_USE, null, other.get().getPullRequest());
        }
        try {
            return new Claim(Status.CLAIMED, proposals.saveAndFlush(new ChangeProposal(project, repositoryId, name, hash, requester, threadId)).getId(), null);
        } catch (final DataIntegrityViolationException raced) {
            return new Claim(Status.IN_PROGRESS, null, null);
        }
    }

    public void opened(final long claim, final long pullRequest) {
        proposals.getReferenceById(claim).opened(pullRequest);
    }

    /** Frees the claim after a failure, so the same proposal can be sent again. */
    public void release(final long claim) {
        proposals.deleteById(claim);
    }

    @Transactional(readOnly = true)
    public boolean isProposal(final long repositoryId, final long pullRequest) {
        return proposals.existsByRepositoryIdAndPullRequest(repositoryId, pullRequest);
    }

    /** The pull requests opened for each of these change-request threads, oldest first (SP-C-0021). */
    @Transactional(readOnly = true)
    public Map<Long, List<Long>> pullRequestsByThread(final Collection<Long> threadIds) {
        if (threadIds.isEmpty()) {
            return Map.of();
        }
        return proposals.findAllByThreadIdInAndPullRequestIsNotNullOrderByIdAsc(threadIds).stream()
                .collect(Collectors.groupingBy(ChangeProposal::getThreadId, Collectors.mapping(ChangeProposal::getPullRequest, Collectors.toList())));
    }
}
