package com.specmorrow.project.entity;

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
@Table(name = "project_operation_outcome")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class ProjectOperationOutcome {
    @Id
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_member_id", updatable = false)
    private ProjectMember member;

    public ProjectOperationOutcome(
            final Long claimId, final Project project, final ProjectMember member) {
        this.id = claimId;
        this.project = project;
        this.member = member;
    }
}
