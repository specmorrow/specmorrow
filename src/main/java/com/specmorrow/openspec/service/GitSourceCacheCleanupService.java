package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import com.specmorrow.infra.configuration.github.GitSourceCache;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Evicts idle Git source caches that no active binding references (ADR sp-029 rule 8). Caches are instance-local,
 * so every instance runs this itself rather than under a cluster-wide scheduler lock. Saved snapshots, prior specs,
 * PR revisions and decisions live in the database and are never touched.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class GitSourceCacheCleanupService {
    private final GitHubRepositoryBindingRepository bindings;
    private final GitSourceCache cache;

    @Scheduled(cron = "0 30 3 * * *", zone = "UTC")
    public void evictIdle() {
        final Set<GitSourceCache.Scope> referenced = new HashSet<>();
        for (final GitHubRepositoryBinding binding : bindings.findAllByDeletedAtAfterOrderByIdAsc(Instant.now())) {
            try {
                referenced.add(new GitSourceCache.Scope(binding.getAppId(), binding.getInstallationId(),
                        binding.getRepositoryId(), binding.getOwner(), binding.getRepository()));
            } catch (final RuntimeException invalid) {
                log.warn("Binding {} has no valid Git cache scope; skipping it", binding.getId());
            }
        }
        log.info("Git source cache cleanup removed {} caches", cache.evictIdle(referenced));
    }
}
