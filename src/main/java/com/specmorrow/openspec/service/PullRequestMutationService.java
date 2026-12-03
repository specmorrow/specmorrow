package com.specmorrow.openspec.service;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.Optional;

import com.specmorrow.common.entity.IdempotencyKey;
import com.specmorrow.common.exception.ConcurrentIdempotentRequestException;
import com.specmorrow.common.exception.IdempotencyKeyReusedException;
import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.repository.IdempotencyKeyRepository;
import com.specmorrow.dto.ChangePullRequestCollectionDto;
import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.entity.PullRequestSyncOutcome;
import com.specmorrow.openspec.exception.GitHubConnectionNotFoundException;
import com.specmorrow.openspec.exception.InvalidOpenSpecImportException;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.openspec.repository.PullRequestSyncOutcomeRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.core.LockConfiguration;
import net.javacrumbs.shedlock.core.LockProvider;
import net.javacrumbs.shedlock.core.SimpleLock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
@Transactional(propagation = Propagation.NOT_SUPPORTED)
public class PullRequestMutationService {
    private final ProjectAccessService access;
    private final GitHubRepositoryBindingRepository bindings;
    private final PullRequestImportService importer;
    private final PullRequestPersistenceService persistence;
    private final LockProvider locks;
    private final PlatformTransactionManager transactionManager;
    private final IdempotencyKeyRepository keys;
    private final PullRequestSyncOutcomeRepository outcomes;
    private final JsonMapper json;

    public ChangePullRequestCollectionDto sync(final String ref, final String subject, final String key, final boolean externalReviewer) {
        return ScenarioRedaction.forReader(sync(ref, subject, key), externalReviewer);
    }

    private ChangePullRequestCollectionDto sync(final String ref, final String subject, final String key) {
        final Project project = access.requireAccess(ref, subject);
        if (key != null) {
            final Optional<IdempotencyKey> saved = keys.findByIdempotencyKeyAndOperation(key, "openspec:pr-sync");
            if (saved.isPresent()) {
                final PullRequestSyncOutcome outcome = outcomes.findByClaimIdAndDeletedAtAfter(saved.get().getId(), Instant.now())
                        .orElseThrow(ProjectNotFoundException::new);
                if (!Objects.equals(outcome.getProjectId(), project.getId()) || !Objects.equals(outcome.getSubject(), subject)) {
                    throw new ProjectNotFoundException();
                }
                if (!Objects.equals(saved.get().getContentFingerprint(), ContentFingerprint.sha256Hex("sync"))) {
                    throw new IdempotencyKeyReusedException();
                }
                return json.readValue(outcome.getPayload(), ChangePullRequestCollectionDto.class);
            }
        }
        final GitHubRepositoryBinding binding = bindings.findByProjectAndDeletedAtAfter(project, Instant.now())
                .orElseThrow(GitHubConnectionNotFoundException::new);
        return synchronize(binding, subject, key);
    }

    public ChangePullRequestCollectionDto synchronize(final GitHubRepositoryBinding binding, final String subject, final String key) {
        return synchronize(binding, subject, key, Duration.ofMinutes(8));
    }

    public ChangePullRequestCollectionDto synchronize(final GitHubRepositoryBinding binding, final String subject,
            final String key, final Duration budget) {
        final Instant started = Instant.now();
        final SimpleLock lock = locks.lock(new LockConfiguration(started, "github-change-pr-sync-" + binding.getId(),
                Duration.ofMinutes(10), Duration.ZERO)).orElseThrow(ConcurrentIdempotentRequestException::new);
        final long deadlineNanos = System.nanoTime() + Math.min(Duration.ofMinutes(8).toNanos(), budget.toNanos());
        final Runnable deadline = () -> {
            if (Thread.currentThread().isInterrupted() || System.nanoTime() >= deadlineNanos) {
                throw new InvalidOpenSpecImportException("PR discovery exceeded its time budget; retry synchronization");
            }
        };
        try {
            final ChangePullRequestCollectionDto saved = persistence.read(binding.getId());
            if (saved.getRetryAfter() != null && saved.getRetryAfter().isAfter(Instant.now())) {
                throw new com.specmorrow.infra.configuration.github.GitHubRateLimitException(saved.getRetryAfter());
            }
            final java.util.List<ChangePullRequestDto> previous = saved.getPullRequests();
            final java.util.concurrent.FutureTask<java.util.List<ChangePullRequestDto>> fetch = new java.util.concurrent.FutureTask<>(
                    () -> importer.fetch(binding, previous, deadline));
            Thread.ofVirtual().name("github-pr-import").start(fetch);
            final java.util.List<ChangePullRequestDto> imported;
            try {
                imported = fetch.get(Math.max(1, deadlineNanos - System.nanoTime()), java.util.concurrent.TimeUnit.NANOSECONDS);
            } catch (final java.util.concurrent.TimeoutException timeout) {
                throw new InvalidOpenSpecImportException("PR discovery exceeded its time budget; retry synchronization");
            } catch (final InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw new InvalidOpenSpecImportException("PR discovery was interrupted; retry synchronization");
            } catch (final java.util.concurrent.ExecutionException failed) {
                if (failed.getCause() instanceof RuntimeException cause) {
                    throw cause;
                }
                throw new InvalidOpenSpecImportException("PR discovery failed; retry synchronization");
            } finally {
                fetch.cancel(true);
            }
            deadline.run();
            final TransactionTemplate tx = new TransactionTemplate(transactionManager);
            tx.setTimeout(Math.max(1, (int) ((deadlineNanos - System.nanoTime()) / 1_000_000_000L)));
            return tx.execute(status -> persistence.publish(binding, imported, started, deadline, subject, key));
        } catch (final RuntimeException failure) {
            persistence.failed(binding.getId(), started, safeFailure(failure),
                    failure instanceof com.specmorrow.infra.configuration.github.GitHubRateLimitException limited ? limited.retryAt() : null);
            throw failure;
        } finally {
            lock.unlock();
        }
    }
    private String safeFailure(final RuntimeException failure) {
        if (failure instanceof InvalidOpenSpecImportException invalid) {
            return "PR discovery failed: " + invalid.getReason();
        }
        if (failure instanceof com.specmorrow.infra.configuration.github.GitHubRateLimitException limited) {
            return "GitHub rate limit reached. Retry after " + limited.retryAt();
        }
        if (failure instanceof com.specmorrow.infra.configuration.github.GitHubClientException rejected) {
            return switch (rejected.statusCode()) {
                case 401 -> "GitHub App authentication failed (HTTP 401). Check the configured App credentials.";
                case 403 -> "GitHub denied PR discovery (HTTP 403). Check installation permissions and PR head access.";
                case 422 -> "The GitHub App lacks a permission discovery needs (Contents: read, Pull requests: read; HTTP 422). Grant it and approve the update.";
                case 404 -> "GitHub could not read a PR or its head (HTTP 404). Check repository and fork access.";
                case 504 -> "GitHub PR discovery request timed out. Try again.";
                default -> "GitHub PR discovery request failed (HTTP " + rejected.statusCode() + "). Try again.";
            };
        }
        return "PR discovery failed unexpectedly. Try again; the last successful collection is retained.";
    }
}
