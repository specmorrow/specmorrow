package com.specmorrow.common.entity;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.SequenceGenerator;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.hibernate.Hibernate;
import org.hibernate.envers.Audited;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/**
 * A database sequence assigns the id before insert so {@code GeneratedInternalRef} can use it in
 * the same insert statement (see openspec/specs/service-internal-reference/spec.md). The PostgreSQL
 * sequence {@code specmorrow_seq} is created in {@code v1.1.xml}; its increment matches the
 * allocation size below.
 *
 * <p>Entity equality is based on persisted identity. Unsaved entities compare equal only to
 * themselves, and the constant hash code remains stable when persistence assigns an id (see
 * openspec/specs/service-persistence/spec.md).
 */
@Getter
@ToString
@MappedSuperclass
@Audited
@SuperBuilder(toBuilder = true)
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@EntityListeners(AuditingEntityListener.class)
public abstract class AbstractCreateEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.SEQUENCE, generator = "specmorrow_seq")
    @SequenceGenerator(
            name = "specmorrow_seq",
            sequenceName = "specmorrow_seq",
            allocationSize = 50)
    @Column(columnDefinition = "BIGINT")
    private Long id;

    @CreatedDate
    @Column(
            name = "created_at",
            columnDefinition = "TIMESTAMP(6) WITH TIME ZONE",
            updatable = false)
    private Instant createdAt;

    protected void setCreatedAt(final Instant createdAt) {
        this.createdAt = createdAt;
    }

    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private String createdBy;

    /**
     * Two entities are the same entity when they are the same row: same type, same non-null {@code
     * id}. An instance with no {@code id} yet (not persisted) equals only itself — it has no
     * identity to compare, and treating two unsaved instances as equal would collapse them in any
     * collection. {@link Hibernate#getClass} rather than {@code getClass()}, so a lazy proxy of a
     * row still compares equal to the loaded instance of that same row.
     */
    @Override
    public final boolean equals(final Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || Hibernate.getClass(this) != Hibernate.getClass(other)) {
            return false;
        }
        return id != null && id.equals(((AbstractCreateEntity) other).getId());
    }

    /**
     * Constant per entity type, deliberately: the {@code id} is null before the insert and assigned
     * by it, so hashing it would change an instance's hash code mid-session and lose it in any
     * hash-based collection it was already in.
     */
    @Override
    public final int hashCode() {
        return Hibernate.getClass(this).hashCode();
    }
}
