package com.specmorrow.review.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.specmorrow.common.entity.AbstractCreateEntity;
import com.specmorrow.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PROTECTED;

/**
 * The GitHub approval attempt for one PR head commit (SP-RV-0057, ADR sp-034). The row is inserted as the claim before
 * GitHub is called: the unique repository, PR and head key makes a concurrent delivery wait and then fail instead of
 * submitting twice. Its outcome is set in the same transaction, so a committed row is never PENDING.
 */
@Entity
@Table(name = "pull_request_approval")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class PullRequestApproval extends AbstractCreateEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(name = "repository_id", nullable = false, updatable = false)
    private long repositoryId;

    @Column(name = "pull_request", nullable = false, updatable = false)
    private long pullRequest;

    @Column(name = "head_sha", nullable = false, length = 64, updatable = false)
    private String headSha;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private Outcome outcome;

    public PullRequestApproval(final Project project, final long repositoryId, final long pullRequest, final String headSha) {
        setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        this.project = project;
        this.repositoryId = repositoryId;
        this.pullRequest = pullRequest;
        this.headSha = headSha;
        this.outcome = Outcome.PENDING;
    }

    public void resolve(final Outcome value) {
        outcome = value;
    }

    public enum Outcome {
        /** Claimed, GitHub not answered yet. */
        PENDING,
        /** GitHub accepted the APPROVE review. */
        SUBMITTED,
        /** The PR was no longer open at the approved head commit, so nothing was sent. */
        SKIPPED,
        /** GitHub refused the review (permission, PR gone or closed); it is not retried. */
        REFUSED
    }
}
