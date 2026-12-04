package com.specmorrow.review.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import com.specmorrow.common.entity.AbstractModifyEntity;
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

@Entity
@Audited
@AuditTable("requirement_decision_audit")
@Table(name = "requirement_decision")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class RequirementDecision extends AbstractModifyEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(name = "repository_id", nullable = false, updatable = false)
    private long repositoryId;

    @Column(nullable = false, length = 1000, updatable = false)
    private String path;

    @Column(nullable = false, length = 2000, updatable = false)
    private String requirement;

    @Column(name = "content_hash", nullable = false, length = 64, updatable = false)
    private String contentHash;

    @Column(nullable = false, length = 32, updatable = false)
    private String decision;

    @Column(name = "pull_request")
    private Long pullRequest;

    @Column(name = "decided_by", nullable = false, updatable = false)
    private String decidedBy;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String reason;

    // Provenance of an imported decision (SP-RV-0022); null for decisions recorded in Specmorrow.
    @Column(name = "import_source", length = 64, updatable = false)
    private String importSource;

    @Column(name = "import_key", length = 128, updatable = false)
    private String importKey;

    @Column(name = "external_decided_at", updatable = false)
    private Instant externalDecidedAt;

    @Column(name = "external_actor_name", updatable = false)
    private String externalActorName;

    // Hash of the reviewed text when an import carried the decision forward to current text (SP-RV-0033); null otherwise.
    @Column(name = "carried_from_hash", length = 64, updatable = false)
    private String carriedFromHash;

    public void setImported(final String source, final String key, final Instant decidedAt, final String actorName) {
        importSource = source;
        importKey = key;
        externalDecidedAt = decidedAt;
        externalActorName = actorName;
    }

    public void setCarriedFromHash(final String value) {
        carriedFromHash = value;
    }

    public void setPullRequest(final Long value) {
        pullRequest = value;
    }

    public void setReason(final String value) {
        reason = value;
    }

    public RequirementDecision(
            final Project project, final long repositoryId, final String path,
            final String requirement, final String contentHash, final String decision, final String decidedBy) {
        setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS)); // column precision, so the record response matches later reads
        this.project = project;
        this.repositoryId = repositoryId;
        this.path = path;
        this.requirement = requirement;
        this.contentHash = contentHash;
        this.decision = decision;
        this.decidedBy = decidedBy;
    }
}
