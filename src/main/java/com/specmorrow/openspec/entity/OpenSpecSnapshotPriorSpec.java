package com.specmorrow.openspec.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractCreateEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

import static lombok.AccessLevel.PROTECTED;

/** A baseline spec as it was before an archived change, read from Git history (SP-O-0008, ADR sp-028). */
@Entity
@Audited
@AuditTable("openspec_snapshot_prior_spec_audit")
@Table(
        name = "openspec_snapshot_prior_spec",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "UQ_OPENSPEC_PRIOR_SPEC",
                        columnNames = {"snapshot_id", "archive", "path"}))
@Getter
@NoArgsConstructor(access = PROTECTED)
public class OpenSpecSnapshotPriorSpec extends AbstractCreateEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snapshot_id", nullable = false, updatable = false)
    private OpenSpecSnapshot snapshot;

    @Column(nullable = false, length = 255, updatable = false)
    private String archive;

    @Column(nullable = false, length = 1000, updatable = false)
    private String path;

    @Column(nullable = false, updatable = false)
    private boolean available;

    @Column(columnDefinition = "TEXT", updatable = false)
    private String content;

    @Column(name = "content_hash", length = 64, updatable = false)
    private String contentHash;

    @Column(name = "source_commit_sha", length = 64, updatable = false)
    private String sourceCommitSha;

    public OpenSpecSnapshotPriorSpec(final OpenSpecSnapshot snapshot, final PriorSpec prior) {
        setCreatedAt(Instant.now());
        this.snapshot = snapshot;
        this.archive = prior.archive();
        this.path = prior.path();
        this.available = prior.available();
        this.content = prior.content();
        this.contentHash = prior.contentHash();
        this.sourceCommitSha = prior.sourceCommitSha();
    }

    public PriorSpec toPriorSpec() {
        return new PriorSpec(archive, path, available, content, contentHash, sourceCommitSha);
    }

    /** A definitive history result; a transient read failure produces no PriorSpec, so the next sync retries it. */
    public record PriorSpec(
            String archive, String path, boolean available, String content, String contentHash, String sourceCommitSha) {
        public static PriorSpec unavailable(final String archive, final String path) {
            return new PriorSpec(archive, path, false, null, null, null);
        }
    }
}
