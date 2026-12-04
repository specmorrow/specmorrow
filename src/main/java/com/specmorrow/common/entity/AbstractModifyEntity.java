package com.specmorrow.common.entity;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import jakarta.persistence.Column;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.MappedSuperclass;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Transient;
import jakarta.persistence.Version;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import org.hibernate.envers.Audited;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;

@Getter
@ToString
@SuperBuilder(toBuilder = true)
@MappedSuperclass
@Audited
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public abstract class AbstractModifyEntity extends AbstractCreateEntity {
    private static final Instant MAX_INSTANT = Instant.parse("9999-12-31T00:00:00.00Z");

    @Column(name = "deleted_at", nullable = false)
    Instant deletedAt;

    @Column(name = "deleted_by")
    String deletedBy;

    @Column(name = "deleted_reason", length = 32)
    @Enumerated(EnumType.STRING)
    DeletedReason deletedReason;

    @LastModifiedDate
    @Column(name = "modified_at", columnDefinition = "TIMESTAMP(6) WITH TIME ZONE")
    private Instant modifiedAt;

    @LastModifiedBy
    @Column(name = "modified_by")
    private String modifiedBy;

    @Version
    @Column(columnDefinition = "smallint")
    private Short sequence;

    @Transient
    @Getter(AccessLevel.NONE)
    @Setter(AccessLevel.NONE)
    private boolean deleted;

    @PrePersist
    public void onCreate() {
        deletedAt = MAX_INSTANT;
        touch();
    }

    @PreUpdate
    public void onDelete() {
        touch();
        if (deleted) {
            deletedBy = modifiedBy;
        }
    }

    /** Auditing stamps actors only (entities own their timestamps), so the modification time is set here. */
    private void touch() {
        modifiedAt = Instant.now().truncatedTo(ChronoUnit.MICROS);
    }

    public void delete(final Instant when) {
        delete(when, DeletedReason.OTHER);
    }

    public void delete(final Instant when, final DeletedReason reason) {
        deletedAt = when;
        deletedReason = reason;
        deleted = true;
    }

    public boolean isDeleted() {
        return deletedAt != null && !deletedAt.equals(MAX_INSTANT);
    }
}
