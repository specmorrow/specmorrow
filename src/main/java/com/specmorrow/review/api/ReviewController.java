package com.specmorrow.review.api;

import java.util.List;

import com.specmorrow.api.ReviewApi;
import com.specmorrow.dto.ChangeRequesterDto;
import com.specmorrow.dto.ChangeReviewSummaryDto;
import com.specmorrow.dto.DecisionEventDto;
import com.specmorrow.dto.DecisionImportRequest;
import com.specmorrow.dto.DecisionImportResultDto;
import com.specmorrow.dto.PullRequestApprovalDto;
import com.specmorrow.dto.RecordRequirementDecisionRequest;
import com.specmorrow.dto.RequirementVersionDto;
import com.specmorrow.dto.ReviewMentionDto;
import com.specmorrow.dto.SetChangeRequesterRequest;
import com.specmorrow.review.service.ChangeRequesterMutationService;
import com.specmorrow.review.service.ChangeRequesterQueryService;
import com.specmorrow.review.service.PullRequestApprovalQueryService;
import com.specmorrow.review.service.RequirementDecisionMutationService;
import com.specmorrow.review.service.RequirementDecisionQueryService;
import com.specmorrow.review.service.ReviewMentionQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
public class ReviewController implements ReviewApi {
    private final RequirementDecisionMutationService decisionMutationService;
    private final RequirementDecisionQueryService decisionQueryService;
    private final ReviewMentionQueryService mentionQueryService;
    private final ChangeRequesterMutationService requesterMutationService;
    private final ChangeRequesterQueryService requesterQueryService;
    private final PullRequestApprovalQueryService approvalQueryService;

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<ChangeRequesterDto> listChangeRequesters(final String ref) {
        return requesterQueryService.list(ref, SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ChangeRequesterDto setChangeRequester(final String ref, final SetChangeRequesterRequest request, final String idempotencyKey) {
        return requesterMutationService.set(ref, SecurityContextHolder.getContext().getAuthentication().getName(), request, idempotencyKey);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public Page<ReviewMentionDto> listMyReviewMentions(final Pageable pageable) {
        // The recipient is always the caller; there is no parameter to read someone else's mentions.
        return mentionQueryService.list(SecurityContextHolder.getContext().getAuthentication().getName(), pageable);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<ChangeReviewSummaryDto> listChangeReviews(final String ref, final String commitSha, final Long pullRequest, final Long sourceRepository) {
        return decisionQueryService.list(ref, commitSha, SecurityContextHolder.getContext().getAuthentication().getName(), pullRequest, sourceRepository);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public PullRequestApprovalDto getPullRequestApproval(final String ref, final String commitSha, final Long pullRequest, final Long sourceRepository) {
        return approvalQueryService.get(ref, commitSha, SecurityContextHolder.getContext().getAuthentication().getName(), pullRequest, sourceRepository);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<ChangeReviewSummaryDto> listBaselineReviews(final String ref, final String commitSha) {
        return decisionQueryService.listBaseline(ref, commitSha, SecurityContextHolder.getContext().getAuthentication().getName());
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<DecisionEventDto> listChangeDecisionHistory(final String ref, final String commitSha, final String changePath,
            final Long pullRequest, final Long sourceRepository) {
        return decisionQueryService.history(ref, commitSha, SecurityContextHolder.getContext().getAuthentication().getName(), changePath, pullRequest, sourceRepository);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<RequirementVersionDto> listRequirementVersions(final String ref, final String commitSha, final String path, final String requirement,
            final Long pullRequest, final Long sourceRepository) {
        return decisionQueryService.versions(ref, commitSha, SecurityContextHolder.getContext().getAuthentication().getName(), path, requirement, pullRequest, sourceRepository);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ChangeReviewSummaryDto recordRequirementDecision(final String ref, final String commitSha,
            final RecordRequirementDecisionRequest request, final String idempotencyKey, final Long pullRequest, final Long sourceRepository) {
        return decisionMutationService.record(ref, commitSha, SecurityContextHolder.getContext().getAuthentication().getName(), request, idempotencyKey, pullRequest, sourceRepository);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public DecisionImportResultDto previewDecisionImport(final String ref, final String commitSha, final DecisionImportRequest request,
            final Long pullRequest, final Long sourceRepository) {
        return decisionQueryService.previewImport(ref, commitSha, SecurityContextHolder.getContext().getAuthentication().getName(), request, pullRequest, sourceRepository);
    }

    @Override
    @PreAuthorize("hasRole('ADMIN')")
    public DecisionImportResultDto importDecisions(final String ref, final String commitSha, final DecisionImportRequest request,
            final String idempotencyKey, final Long pullRequest, final Long sourceRepository) {
        return decisionMutationService.commitImport(ref, commitSha, SecurityContextHolder.getContext().getAuthentication().getName(), request, idempotencyKey, pullRequest, sourceRepository);
    }
}
