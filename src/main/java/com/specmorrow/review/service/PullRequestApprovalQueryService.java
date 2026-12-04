package com.specmorrow.review.service;

import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.PullRequestApprovalDto;
import com.specmorrow.openspec.service.PullRequestQueryService;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.PullRequestApproval;
import com.specmorrow.review.repository.PullRequestApprovalRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The GitHub approval outcome of a PR source's saved head commit; see openspec/specs/review/spec.md (SP-RV-0059). */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class PullRequestApprovalQueryService {
    private final PullRequestQueryService pullRequests;
    private final ProjectAccessService access;
    private final PullRequestApprovalRepository approvals;

    public PullRequestApprovalDto get(final String ref, final String sha, final String subject, final long pullRequest, final long sourceRepository) {
        // Resolving the saved revision gives the same non-disclosing 404 as the PR source's summaries (SP-RV-0001).
        final ChangePullRequestDto revision = pullRequests.revision(ref, subject, pullRequest, sha, false, sourceRepository);
        final Project project = access.requireAccess(ref, subject);
        return new PullRequestApprovalDto().status(approvals
                .findByProjectAndRepositoryIdAndPullRequestAndHeadSha(project, revision.getRepositoryId(), pullRequest, revision.getHeadSha())
                .map(row -> status(row.getOutcome()))
                .orElse(PullRequestApprovalDto.StatusEnum.NONE));
    }

    private static PullRequestApprovalDto.StatusEnum status(final PullRequestApproval.Outcome outcome) {
        return switch (outcome) {
            // A committed row is never PENDING (ADR sp-034 rule 4); treat one as not yet attempted.
            case PENDING -> PullRequestApprovalDto.StatusEnum.NONE;
            case SUBMITTED -> PullRequestApprovalDto.StatusEnum.SUBMITTED;
            case SKIPPED -> PullRequestApprovalDto.StatusEnum.SKIPPED;
            case REFUSED -> PullRequestApprovalDto.StatusEnum.REFUSED;
        };
    }
}
