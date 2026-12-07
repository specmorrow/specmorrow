package com.specmorrow.project.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractModifyEntity;
import com.specmorrow.common.reference.HasInternalRef;
import com.specmorrow.common.reference.ReferenceType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.NaturalId;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

import static lombok.AccessLevel.PROTECTED;

@Entity
@Audited
@AuditTable("project_audit")
@Table(
        name = "project",
        uniqueConstraints =
                @UniqueConstraint(name = "UQ_PROJECTS_INTERNAL_REF", columnNames = "internal_ref"))
@Getter
@NoArgsConstructor(access = PROTECTED)
public class Project extends AbstractModifyEntity implements HasInternalRef {
    @NaturalId
    @Column(name = "internal_ref", nullable = false, length = 64, updatable = false)
    private String internalRef;

    @Override
    public ReferenceType referenceType() {
        return ReferenceType.PROJECT;
    }

    @Override
    public void internalRef(final String internalRef) {
        this.internalRef = internalRef;
    }

    @Column(nullable = false, length = 255)
    private String name;

    @Column(name = "owner_subject", nullable = false, length = 255, updatable = false)
    private String ownerSubject;

    public Project(final String name, final String ownerSubject) {
        this.name = name;
        this.ownerSubject = ownerSubject;
        setCreatedAt(Instant.now());
    }

    public void rename(final String name) {
        this.name = name;
    }
}
