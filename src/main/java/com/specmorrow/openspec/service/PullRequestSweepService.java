package com.specmorrow.openspec.service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import com.specmorrow.common.service.AuditRevisionListener;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.entity.PullRequestSweepCursor;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.openspec.repository.PullRequestSweepCursorRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PullRequestSweepService {
    private final GitHubRepositoryBindingRepository bindings;
    private final PullRequestSweepCursorRepository cursors;
    private final PullRequestMutationService sync;

    @Scheduled(cron = "0 */15 * * * *", zone = "UTC")
    @SchedulerLock(name = "github-change-pr-discovery", lockAtLeastFor = "PT1M", lockAtMostFor = "PT14M")
    public void discover() {
        sweep(Duration.ofMinutes(12));
    }

    public void sweep(final Duration budget) {
        final long deadline = System.nanoTime() + budget.toNanos();
        PullRequestSweepCursor cursor = cursors.findFirstByDeletedAtAfterOrderByIdAsc(Instant.now()).orElseGet(() -> cursors.save(new PullRequestSweepCursor(0L)));
        final List<GitHubRepositoryBinding> active = bindings.findAllByDeletedAtAfterOrderByIdAsc(Instant.now());
        final long lastBinding = cursor.getLastBindingId();
        final List<GitHubRepositoryBinding> ordered = java.util.stream.Stream.concat(
                active.stream().filter(binding -> binding.getId() > lastBinding),
                active.stream().filter(binding -> binding.getId() <= lastBinding)).toList();
        for (final GitHubRepositoryBinding binding : ordered) {
            if (System.nanoTime() >= deadline) {
                return;
            }
            try {
                sync.synchronize(binding, AuditRevisionListener.SYSTEM_PRINCIPAL, null, Duration.ofNanos(deadline - System.nanoTime()));
            } catch (final RuntimeException failure) {
                log.warn("Scheduled PR discovery did not complete for binding {} ({}/{}): {}; continuing sweep",
                        binding.getId(), binding.getOwner(), binding.getRepository(), failure.getClass().getSimpleName());
            }
            cursor.setLastBindingId(binding.getId());
            cursor = cursors.save(cursor);
        }
    }
}
