package com.specmorrow.review.service;

import java.util.function.Function;

import com.specmorrow.dto.DecisionActorDto;
import com.specmorrow.infra.configuration.github.GitHubPullRequestReviewWriteService.Result;
import com.specmorrow.openspec.service.ChangeProposalClaimService;
import com.specmorrow.openspec.service.PullRequestApprovalSubmitService;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.repository.ProjectRepository;
import com.specmorrow.review.entity.PullRequestApproval;
import com.specmorrow.review.repository.PullRequestApprovalRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.stereotype.Service;

/**
 * Approves a fully approved PR on GitHub after the decision commits (SP-RV-0057, ADR sp-034). A thrown transient
 * failure leaves the event publication incomplete, so the outbox retries it and the claim row rolls back with it.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PullRequestApprovalListener {
    // GitHub limits a review body to 65536 characters.
    private static final int BODY_LIMIT = 60_000;
    private final PullRequestApprovalRepository approvals;
    private final ProjectRepository projects;
    private final PullRequestApprovalSubmitService github;
    private final ReviewActors actors;
    private final ChangeProposalClaimService proposals;

    @ApplicationModuleListener
    public void approve(final PullRequestChangesApproved event) {
        if (approvals.existsByRepositoryIdAndPullRequestAndHeadSha(event.repositoryId(), event.pullRequest(), event.headSha())) {
            return;
        }
        // GitHub does not let the App approve a pull request it opened; a person approves it (SP-K-0019, ADR sp-041).
        if (proposals.isProposal(event.repositoryId(), event.pullRequest())) {
            return;
        }
        final Project project = projects.getReferenceById(event.projectId());
        // Flushed before GitHub is called: a concurrent delivery for the same head waits on the unique key and fails.
        final PullRequestApproval approval = approvals.saveAndFlush(
                new PullRequestApproval(project, event.repositoryId(), event.pullRequest(), event.headSha()));
        final Result result = github.approve(project, event.repositoryId(), event.pullRequest(), event.headSha(), body(event));
        approval.resolve(switch (result) {
            case SUBMITTED -> PullRequestApproval.Outcome.SUBMITTED;
            case NOT_OPEN_AT_HEAD -> PullRequestApproval.Outcome.SKIPPED;
            case REFUSED -> PullRequestApproval.Outcome.REFUSED;
        });
        if (result == Result.REFUSED) {
            log.warn("GitHub refused the approval of PR {} in repository {}; check the App's Pull requests permission",
                    event.pullRequest(), event.repositoryId());
        }
    }

    static String body(final PullRequestChangesApproved event, final Function<String, DecisionActorDto> names) {
        final StringBuilder body = new StringBuilder("Approved in Specmorrow: every requirement of this pull request is approved.\n");
        for (final PullRequestChangesApproved.Change change : event.changes()) {
            body.append("\n**").append(change.name()).append("**\n");
            for (final PullRequestChangesApproved.Approval approval : change.approvals()) {
                final String name = names.apply(approval.approver()).getDisplayName();
                // An unresolvable account yields its subject, which must not leave Specmorrow.
                body.append("- ").append(approval.requirement()).append(": approved by ")
                        .append(name.equals(approval.approver()) ? "a project member" : name).append('\n');
            }
        }
        return body.length() <= BODY_LIMIT ? body.toString() : body.substring(0, BODY_LIMIT) + "\n…";
    }

    private String body(final PullRequestChangesApproved event) {
        return body(event, actors.resolver());
    }
}
