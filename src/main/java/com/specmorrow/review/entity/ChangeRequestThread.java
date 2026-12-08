package com.specmorrow.review.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.specmorrow.common.entity.AbstractModifyEntity;
import com.specmorrow.common.reference.HasInternalRef;
import com.specmorrow.common.reference.ReferenceType;
import com.specmorrow.project.entity.Project;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

import static lombok.AccessLevel.PROTECTED;

/** A discussion opened by a CHANGES_REQUESTED decision; see openspec/specs/comment/spec.md. */
@Entity
@Audited
@AuditTable("change_request_thread_audit")
@Table(name = "change_request_thread")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class ChangeRequestThread extends AbstractModifyEntity implements HasInternalRef {
    @Column(name = "internal_ref", nullable = false, length = 64, updatable = false)
    private String internalRef;

    @Override
    public ReferenceType referenceType() {
        return ReferenceType.COMMENT;
    }

    @Override
    public void internalRef(final String internalRef) {
        this.internalRef = internalRef;
    }

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(name = "repository_id", nullable = false, updatable = false)
    private long repositoryId;

    @Column(name = "pull_request", updatable = false)
    private Long pullRequest;

    @Column(nullable = false, length = 1000, updatable = false)
    private String path;

    @Column(nullable = false, length = 2000, updatable = false)
    private String requirement;

    @Column(name = "content_hash", nullable = false, length = 64, updatable = false)
    private String contentHash;

    @Column(nullable = false, length = 16, updatable = false)
    private String kind;

    // Null for a discussion, which no decision opens.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "decision_id", updatable = false)
    private RequirementDecision decision;

    @Column(length = 2000, updatable = false)
    private String quote;

    @Column(length = 2000, updatable = false)
    private String suggestion;

    @Column(name = "requested_text", columnDefinition = "TEXT", updatable = false)
    private String requestedText;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(name = "requested_by", nullable = false, updatable = false)
    private String requestedBy;

    // Per-project number of a change request, null for a discussion (SP-C-0018).
    @Column(updatable = false)
    private Integer number;

    // Who recorded a change request on the requester's behalf; null when the requester entered it (SP-C-0016).
    @Column(name = "entered_by", updatable = false)
    private String enteredBy;

    public ChangeRequestThread(final RequirementDecision decision, final String requestedText, final String quote, final String suggestion) {
        // Same instant as the decision, so the workspace can pair the decision event with its thread (SP-RV-0009).
        setCreatedAt(decision.getCreatedAt());
        this.project = decision.getProject();
        this.repositoryId = decision.getRepositoryId();
        this.pullRequest = decision.getPullRequest();
        this.path = decision.getPath();
        this.requirement = decision.getRequirement();
        // SP-RV-0033: a carried-forward request stays on the reviewed text, so it reads as outdated (SP-C-0006).
        this.contentHash = decision.getCarriedFromHash() == null ? decision.getContentHash() : decision.getCarriedFromHash();
        this.kind = "CHANGE_REQUEST";
        this.decision = decision;
        this.requestedText = requestedText;
        this.quote = quote;
        this.suggestion = suggestion;
        this.status = "OPEN";
        this.requestedBy = decision.getDecidedBy();
    }

    /** A discussion started on a requirement without a decision (SP-C-0011). */
    public ChangeRequestThread(final Project project, final long repositoryId, final Long pullRequest, final String path, final String requirement,
            final String contentHash, final String requestedText, final String startedBy) {
        setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        this.kind = "DISCUSSION";
        this.project = project;
        this.repositoryId = repositoryId;
        this.pullRequest = pullRequest;
        this.path = path;
        this.requirement = requirement;
        this.contentHash = contentHash;
        this.requestedText = requestedText;
        this.status = "OPEN";
        this.requestedBy = startedBy;
    }

    /** Gives the change request its project number; before the first save only. */
    public void numbered(final int number) {
        this.number = number;
    }

    /** Names {@code requester} as the requester, keeping the recording member as the one who entered it; before the first save only. */
    public void requestedOnBehalfOf(final String requester) {
        if (requester != null && !requester.equals(requestedBy)) {
            enteredBy = requestedBy;
            requestedBy = requester;
        }
    }

    public void setStatus(final String value) {
        status = value;
    }
}
