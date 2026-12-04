package com.specmorrow.project.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractModifyEntity;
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
@AuditTable("project_member_audit")
@Table(name = "project_member")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class ProjectMember extends AbstractModifyEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false, updatable = false)
    private Project project;

    @Column(nullable = false, length = 255, updatable = false)
    private String subject;

    public ProjectMember(final Project project, final String subject) {
        this.project = project;
        this.subject = subject;
        setCreatedAt(Instant.now());
    }
}
