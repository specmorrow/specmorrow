package com.specmorrow.openspec.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractCreateEntity;
import com.specmorrow.project.entity.Project;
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

@Entity
@Audited
@AuditTable("openspec_snapshot_audit")
@Table(
        name = "openspec_snapshot",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "UQ_OPENSPEC_PROJECT_SHA",
                        columnNames = {"project_id", "repository_id", "source_commit_sha"}))
@Getter
@NoArgsConstructor(access = PROTECTED)
public class OpenSpecSnapshot extends AbstractCreateEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(name = "repository_id", nullable = false, updatable = false)
    private long repositoryId;

    @Column(name = "source_commit_sha", nullable = false, length = 64, updatable = false)
    private String sourceCommitSha;

    @Column(name = "default_branch", nullable = false, length = 255, updatable = false)
    private String defaultBranch;

    @Column(name = "content_hash", nullable = false, length = 64, updatable = false)
    private String contentHash;

    @Column(name = "synced_at", nullable = false, updatable = false)
    private Instant syncedAt;

    @Column(name = "file_count", nullable = false, updatable = false)
    private int fileCount;

    public OpenSpecSnapshot(
            final Project project,
            final long repositoryId,
            final String sourceCommitSha,
            final String defaultBranch,
            final String contentHash,
            final Instant syncedAt,
            final int fileCount) {
        this.project = project;
        this.repositoryId = repositoryId;
        this.sourceCommitSha = sourceCommitSha;
        this.defaultBranch = defaultBranch;
        this.contentHash = contentHash;
        this.syncedAt = syncedAt;
        this.fileCount = fileCount;
        setCreatedAt(syncedAt);
    }
}
