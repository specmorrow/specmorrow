package com.specmorrow.openspec.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.specmorrow.common.entity.AbstractCreateEntity;
import com.specmorrow.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static lombok.AccessLevel.PROTECTED;

/**
 * A change proposal sent to GitHub (SP-K-0013, ADR sp-041). The row is inserted as the claim before GitHub is called;
 * its pull request number is set once the PR exists. It stores the content hash and the requester's subject, never
 * the proposed text.
 */
@Entity
@Table(name = "change_proposal")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class ChangeProposal extends AbstractCreateEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(name = "repository_id", nullable = false, updatable = false)
    private long repositoryId;

    @Column(nullable = false, length = 64, updatable = false)
    private String name;

    @Column(name = "content_hash", nullable = false, length = 64, updatable = false)
    private String contentHash;

    @Column(nullable = false, updatable = false)
    private String requester;

    @Column(name = "pull_request")
    private Long pullRequest;

    // The change request this proposal answers (SP-K-0022); null when none.
    @Column(name = "thread_id", updatable = false)
    private Long threadId;

    public ChangeProposal(final Project project, final long repositoryId, final String name, final String contentHash,
            final String requester, final Long threadId) {
        setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        this.project = project;
        this.repositoryId = repositoryId;
        this.name = name;
        this.contentHash = contentHash;
        this.requester = requester;
        this.threadId = threadId;
    }

    public void opened(final long number) {
        pullRequest = number;
    }
}
