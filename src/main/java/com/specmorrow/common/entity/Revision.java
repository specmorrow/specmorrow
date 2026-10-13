package com.specmorrow.common.entity;

import java.time.Instant;
import java.util.Date;

import com.specmorrow.common.service.AuditRevisionListener;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Transient;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.envers.RevisionEntity;
import org.hibernate.envers.RevisionNumber;
import org.hibernate.envers.RevisionTimestamp;

@Getter
@Setter
@Entity
@Table(name = "revision")
@EqualsAndHashCode
@RevisionEntity(AuditRevisionListener.class)
public class Revision {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @RevisionNumber
    private Long id;

    @RevisionTimestamp
    private Date revisionTimestamp;

    private String by;

    @Transient
    public Instant getRevisionDate() {
        return revisionTimestamp.toInstant();
    }
}
