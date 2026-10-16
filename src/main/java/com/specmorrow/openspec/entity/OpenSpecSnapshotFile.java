package com.specmorrow.openspec.entity;

import java.time.Instant;

import com.specmorrow.common.entity.AbstractCreateEntity;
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
@AuditTable("openspec_snapshot_file_audit")
@Table(
        name = "openspec_snapshot_file",
        uniqueConstraints =
                @UniqueConstraint(
                        name = "UQ_OPENSPEC_FILE_PATH",
                        columnNames = {"snapshot_id", "path"}))
@Getter
@NoArgsConstructor(access = PROTECTED)
public class OpenSpecSnapshotFile extends AbstractCreateEntity {
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snapshot_id", nullable = false, updatable = false)
    private OpenSpecSnapshot snapshot;

    @Column(nullable = false, length = 1000, updatable = false)
    private String path;

    @Column(nullable = false, columnDefinition = "TEXT", updatable = false)
    private String content;

    @Column(name = "content_hash", nullable = false, length = 64, updatable = false)
    private String contentHash;

    @Column(nullable = false, updatable = false)
    private boolean archived;

    public OpenSpecSnapshotFile(
            final OpenSpecSnapshot snapshot,
            final String path,
            final String content,
            final String contentHash,
            final boolean archived) {
        setCreatedAt(Instant.now());
        this.snapshot = snapshot;
        this.path = path;
        this.content = content;
        this.contentHash = contentHash;
        this.archived = archived;
    }
}
