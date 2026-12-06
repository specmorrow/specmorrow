package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import com.specmorrow.common.entity.IdempotencyKey;
import com.specmorrow.common.exception.ConcurrentIdempotentRequestException;
import com.specmorrow.common.repository.IdempotencyKeyRepository;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.entity.OpenSpecOperationOutcome;
import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.OpenSpecSnapshotFile;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec.PriorSpec;
import com.specmorrow.openspec.exception.GitHubConnectionNotFoundException;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.openspec.repository.OpenSpecOperationOutcomeRepository;
import com.specmorrow.openspec.repository.OpenSpecSnapshotFileRepository;
import com.specmorrow.openspec.repository.OpenSpecSnapshotPriorSpecRepository;
import com.specmorrow.openspec.repository.OpenSpecSnapshotRepository;
import com.specmorrow.project.entity.Project;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class OpenSpecSnapshotPersistenceService {
    private final OpenSpecSnapshotRepository snapshots;
    private final OpenSpecSnapshotFileRepository files;
    private final OpenSpecSnapshotPriorSpecRepository priorSpecs;
    private final GitHubRepositoryBindingRepository bindings;
    private final OpenSpecOperationOutcomeRepository outcomes;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final BaselineIndexService baselineIndex;

    public OpenSpecSnapshot save(
            final Project project,
            final GitHubRepositoryBinding binding,
            final String sha,
            final String branch,
            final List<OpenSpecImportService.ImportedFile> imported,
            final List<PriorSpec> priors,
            final String contentHash) {
        final Optional<OpenSpecSnapshot> existing =
                snapshots.findByProjectAndSourceCommitShaAndRepositoryId(
                        project, sha, binding.getRepositoryId());
        final Instant now = Instant.now();
        final OpenSpecSnapshot snapshot =
                existing.orElseGet(
                        () ->
                                snapshots.saveAndFlush(
                                        new OpenSpecSnapshot(
                                                project,
                                                binding.getRepositoryId(),
                                                sha,
                                                branch,
                                                contentHash,
                                                now,
                                                imported.size())));
        if (existing.isEmpty()) {
            files.saveAll(
                    imported.stream()
                            .map(
                                    file ->
                                            new OpenSpecSnapshotFile(
                                                    snapshot,
                                                    file.path(),
                                                    file.content(),
                                                    file.contentHash(),
                                                    file.archived()))
                            .toList());
        }
        // Same transaction as the snapshot (design D2); also completes a snapshot saved before the index existed.
        baselineIndex.indexIfMissing(snapshot, imported);
        // A re-sync of the same commit only adds entries an earlier attempt could not read.
        final Set<String> saved = new HashSet<>();
        priorSpecs.findAllBySnapshot(snapshot).forEach(prior -> saved.add(prior.getArchive() + '\n' + prior.getPath()));
        priorSpecs.saveAll(
                priors.stream()
                        .filter(prior -> saved.add(prior.archive() + '\n' + prior.path()))
                        .map(prior -> new OpenSpecSnapshotPriorSpec(snapshot, prior))
                        .toList());
        binding.setDefaultBranch(branch);
        binding.synced(sha, snapshot.getSyncedAt());
        return snapshot;
    }

    public OpenSpecSnapshot saveSynced(
            final Project project,
            final GitHubRepositoryBinding originalBinding,
            final String sha,
            final String branch,
            final List<OpenSpecImportService.ImportedFile> imported,
            final List<PriorSpec> priors,
            final String contentHash,
            final String idempotencyKey,
            final String fingerprint) {
        Long claimId = null;
        if (idempotencyKey != null) {
            try {
                final IdempotencyKey claim =
                        idempotencyKeys.saveAndFlush(
                                IdempotencyKey.builder()
                                        .idempotencyKey(idempotencyKey)
                                        .operation("openspec:sync")
                                        .contentFingerprint(fingerprint)
                                        .createdAt(Instant.now())
                                        .build());
                claimId = claim.getId();
            } catch (final DataIntegrityViolationException race) {
                throw new ConcurrentIdempotentRequestException();
            }
        }
        final GitHubRepositoryBinding binding =
                bindings.findByIdAndDeletedAtAfter(originalBinding.getId(), Instant.now())
                        .orElseThrow(
                                GitHubConnectionNotFoundException
                                        ::new);
        final OpenSpecSnapshot snapshot = save(project, binding, sha, branch, imported, priors, contentHash);
        if (claimId != null) {
            outcomes.save(
                    new OpenSpecOperationOutcome(
                            claimId, project, binding, snapshot));
        }
        return snapshot;
    }

    public void outcome(
            final long claimId,
            final Project project,
            final GitHubRepositoryBinding binding,
            final OpenSpecSnapshot snapshot) {
        outcomes.save(
                new OpenSpecOperationOutcome(
                        claimId, project, binding, snapshot));
    }

    public GitHubRepositoryBinding replaceClaimed(
            final Project project,
            final GitHubRepositoryBinding current,
            final String appId,
            final long installationId,
            final long repositoryId,
            final String owner,
            final String repository,
            final String branch,
            final String sha,
            final List<OpenSpecImportService.ImportedFile> imported,
            final List<PriorSpec> priors,
            final String contentHash,
            final String idempotencyKey,
            final String fingerprint) {
        Long claimId = null;
        if (idempotencyKey != null) {
            try {
                final IdempotencyKey claim =
                        idempotencyKeys.saveAndFlush(
                                IdempotencyKey.builder()
                                        .idempotencyKey(idempotencyKey)
                                        .operation("project:connect-github")
                                        .contentFingerprint(fingerprint)
                                        .createdAt(Instant.now())
                                        .build());
                claimId = claim.getId();
            } catch (final DataIntegrityViolationException race) {
                throw new ConcurrentIdempotentRequestException();
            }
        }
        final GitHubRepositoryBinding binding =
                replace(
                        project,
                        current,
                        appId,
                        installationId,
                        repositoryId,
                        owner,
                        repository,
                        branch,
                        sha,
                        imported,
                        priors,
                        contentHash);
        if (claimId != null) {
            outcomes.save(
                    new OpenSpecOperationOutcome(
                            claimId, project, binding, null));
        }
        return binding;
    }

    public GitHubRepositoryBinding replace(
            final Project project,
            final GitHubRepositoryBinding current,
            final String appId,
            final long installationId,
            final long repositoryId,
            final String owner,
            final String repository,
            final String branch,
            final String sha,
            final List<OpenSpecImportService.ImportedFile> imported,
            final List<PriorSpec> priors,
            final String contentHash) {
        if (current != null) {
            bindings.findByIdAndDeletedAtAfter(current.getId(), Instant.now())
                    .orElseThrow(
                            GitHubConnectionNotFoundException
                                    ::new)
                    .delete(Instant.now());
        }
        final GitHubRepositoryBinding next =
                bindings.saveAndFlush(
                        new GitHubRepositoryBinding(
                                project,
                                appId,
                                installationId,
                                repositoryId,
                                owner,
                                repository,
                                branch));
        save(project, next, sha, branch, imported, priors, contentHash);
        return next;
    }

    public GitHubRepositoryBinding saveFailedFirst(
            final Project project,
            final String appId,
            final long installationId,
            final long repositoryId,
            final String owner,
            final String repository,
            final String branch,
            final String message) {
        final GitHubRepositoryBinding binding =
                bindings.saveAndFlush(
                        new GitHubRepositoryBinding(
                                project,
                                appId,
                                installationId,
                                repositoryId,
                                owner,
                                repository,
                                branch));
        binding.failed(message);
        return binding;
    }

    @org.springframework.transaction.annotation.Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.REQUIRES_NEW)
    public void failed(final GitHubRepositoryBinding binding, final String message) {
        bindings.findByIdAndDeletedAtAfter(binding.getId(), Instant.now())
                .ifPresent(current -> current.failed(message));
    }

    public void disconnect(final GitHubRepositoryBinding binding) {
        binding.delete(Instant.now());
    }
}
