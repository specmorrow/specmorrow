package com.specmorrow.review.service;

import java.util.List;

/**
 * Every requirement of every change a PR imports at {@code headSha} is approved (SP-RV-0057). Approvers are subjects;
 * their names are resolved when the review is written (ADR sp-032).
 */
public record PullRequestChangesApproved(Long projectId, long repositoryId, long pullRequest, String headSha, List<Change> changes) {
    public record Change(String name, List<Approval> approvals) { }

    public record Approval(String requirement, String approver) { }
}
