package com.specmorrow.openspec.entity;

import com.specmorrow.project.entity.Project;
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
@Table(name = "openspec_operation_outcome")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class OpenSpecOperationOutcome {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "binding_id", updatable = false)
    private GitHubRepositoryBinding binding;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "snapshot_id", updatable = false)
    private OpenSpecSnapshot snapshot;

    public OpenSpecOperationOutcome(
            final Long claimId,
            final Project project,
            final GitHubRepositoryBinding binding,
            final OpenSpecSnapshot snapshot) {
        this.id = claimId;
        this.project = project;
        this.binding = binding;
        this.snapshot = snapshot;
    }
}
