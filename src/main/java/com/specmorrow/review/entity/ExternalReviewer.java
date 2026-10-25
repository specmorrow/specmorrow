package com.specmorrow.review.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import com.specmorrow.common.entity.AbstractModifyEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.envers.AuditTable;
import org.hibernate.envers.Audited;

import static lombok.AccessLevel.PROTECTED;

/** Maps a reviewer name of an external review tool to a Keycloak account (SP-RV-0020, ADR sp-030). */
@Entity
@Audited
@AuditTable("external_reviewer_audit")
@Table(name = "external_reviewer")
@Getter
@NoArgsConstructor(access = PROTECTED)
public class ExternalReviewer extends AbstractModifyEntity {
    @Column(nullable = false, length = 64, updatable = false)
    private String source;

    @Column(nullable = false, updatable = false)
    private String name;

    @Column(name = "account_subject", nullable = false)
    private String accountSubject;

    public ExternalReviewer(final String source, final String name, final String accountSubject) {
        setCreatedAt(Instant.now().truncatedTo(ChronoUnit.MICROS));
        this.source = source;
        this.name = name;
        this.accountSubject = accountSubject;
    }

    public void setAccountSubject(final String value) {
        accountSubject = value;
    }
}
