package com.specmorrow.openspec.entity;

import java.time.Instant;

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
@AuditTable("github_repository_binding_audit")
@Table(name = "github_repository_binding")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class GitHubRepositoryBinding extends AbstractModifyEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(name = "app_id", nullable = false, length = 64)
    private String appId;

    @Column(name = "installation_id", nullable = false)
    private long installationId;

    @Column(name = "repository_id", nullable = false)
    private long repositoryId;

    @Column(nullable = false, length = 255)
    private String owner;

    @Column(nullable = false, length = 255)
    private String repository;

    @Column(name = "default_branch", nullable = false, length = 255)
    private String defaultBranch;

    @Column(name = "sync_status", nullable = false, length = 32)
    private String syncStatus;

    @Column(name = "sync_error", length = 500)
    private String syncError;

    @Column(name = "last_successful_commit_sha", length = 64)
    private String lastSuccessfulCommitSha;

    @Column(name = "last_synced_at")
    private Instant lastSyncedAt;

    public GitHubRepositoryBinding(
            final Project project,
            final String appId,
            final long installationId,
            final long repositoryId,
            final String owner,
            final String repository,
            final String defaultBranch) {
        setCreatedAt(Instant.now());
        this.project = project;
        this.appId = appId;
        this.installationId = installationId;
        this.repositoryId = repositoryId;
        this.owner = owner;
        this.repository = repository;
        this.defaultBranch = defaultBranch;
        this.syncStatus = "PENDING";
    }

    public void synced(final String sha, final Instant at) {
        syncStatus = "SYNCED";
        syncError = null;
        lastSuccessfulCommitSha = sha;
        lastSyncedAt = at;
    }

    public void failed(final String error) {
        syncStatus = "ERROR";
        syncError = error;
    }

    public void setDefaultBranch(final String value) {
        defaultBranch = value;
    }
}
