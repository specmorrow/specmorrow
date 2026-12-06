package com.specmorrow.openspec.service;

import java.util.List;

import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.repository.OpenSpecSnapshotFileRepository;
import com.specmorrow.openspec.repository.OpenSpecSnapshotRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

/** Indexes each project's latest existing snapshot at startup; snapshots already marked complete are skipped. */
@Component
@RequiredArgsConstructor
@Slf4j
public class BaselineIndexBackfill implements ApplicationRunner {
    private final OpenSpecSnapshotRepository snapshots;
    private final OpenSpecSnapshotFileRepository files;
    private final BaselineIndexService index;
    private final TransactionTemplate transactions;

    @Override
    public void run(final ApplicationArguments arguments) {
        backfill();
    }

    /** Returns how many snapshots it indexed. */
    public int backfill() {
        int indexed = 0;
        final List<Long> ids = transactions.execute(status -> snapshots.findLatestPerProject().stream()
                .map(OpenSpecSnapshot::getId)
                .toList());
        for (final Long id : ids) {
            try {
                if (Boolean.TRUE.equals(transactions.execute(status -> indexSnapshot(id)))) {
                    indexed++;
                }
            } catch (final RuntimeException failure) {
                // One bad snapshot must not stop the others, or the application from starting.
                log.warn("Spec index backfill failed for snapshot {}", id, failure);
            }
        }
        return indexed;
    }

    private boolean indexSnapshot(final long id) {
        final OpenSpecSnapshot snapshot = snapshots.findById(id).orElseThrow();
        return index.indexIfMissing(snapshot, files.findAllBySnapshotOrderByPathAsc(snapshot).stream()
                .map(file -> new OpenSpecImportService.ImportedFile(
                        file.getPath(), file.getContent(), file.getContentHash(), file.isArchived()))
                .toList());
    }
}
