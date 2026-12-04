package com.specmorrow.review.entity;

import com.specmorrow.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PROTECTED;

@Entity
@Table(name = "decision_operation_outcome")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class DecisionOperationOutcome {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(name = "source_commit_sha", nullable = false, length = 64, updatable = false)
    private String sourceCommitSha;

    @Column(nullable = false, updatable = false)
    private String subject;

    @Column(nullable = false, columnDefinition = "TEXT", updatable = false)
    private String response;

    @Column(name = "source_repository")
    private Long sourceRepository;

    public void setSourceRepository(final Long value) {
        sourceRepository = value;
    }

    @Column(name = "pull_request")
    private Long pullRequest;

    public void setPullRequest(final Long value) {
        pullRequest = value;
    }

    public DecisionOperationOutcome(final Long claimId, final Project project, final String sha,
            final String subject, final String response) {
        this.id = claimId;
        this.project = project;
        this.sourceCommitSha = sha;
        this.subject = subject;
        this.response = response;
    }
}
