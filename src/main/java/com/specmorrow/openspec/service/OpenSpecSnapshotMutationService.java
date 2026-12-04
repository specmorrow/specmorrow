package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

import com.specmorrow.common.entity.IdempotencyKey;
import com.specmorrow.common.exception.ConcurrentIdempotentRequestException;
import com.specmorrow.common.exception.IdempotencyKeyReusedException;
import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.repository.IdempotencyKeyRepository;
import com.specmorrow.dto.OpenSpecSnapshotSummaryDto;
import com.specmorrow.infra.configuration.github.GitHubClientException;
import com.specmorrow.infra.configuration.github.GitHubRepositoryReadService;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.entity.OpenSpecOperationOutcome;
import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec.PriorSpec;
import com.specmorrow.openspec.exception.GitHubConnectionNotFoundException;
import com.specmorrow.openspec.exception.InvalidOpenSpecImportException;
import com.specmorrow.openspec.mapper.OpenSpecSnapshotMapper;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.openspec.repository.OpenSpecOperationOutcomeRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional
public class OpenSpecSnapshotMutationService {
    private final ProjectAccessService access;
    private final GitHubRepositoryBindingRepository bindings;
    private final GitHubRepositoryReadService github;
    private final OpenSpecImportService importer;
    private final OpenSpecPriorSpecImportService priorSpecs;
    private final OpenSpecSnapshotPersistenceService persistence;
    private final OpenSpecSnapshotMapper mapper;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final OpenSpecOperationOutcomeRepository outcomes;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public OpenSpecSnapshotSummaryDto sync(
            final String ref, final String subject, final boolean admin, final String idempotencyKey) {
        final Project project = access.requireAccess(ref, subject);
        final String fingerprint = idempotencyKey == null ? null : ContentFingerprint.sha256Hex("sync");
        if (idempotencyKey != null) {
            final Optional<IdempotencyKey> existing =
                    idempotencyKeys.findByIdempotencyKeyAndOperation(
                            idempotencyKey, "openspec:sync");
            if (existing.isPresent()) {
                final OpenSpecOperationOutcome outcome =
                        outcomes.findByIdAndProject_Id(existing.get().getId(), project.getId())
                                .orElseThrow(ProjectNotFoundException::new);
                if (!Objects.equals(
                        existing.get().getContentFingerprint(), fingerprint)) {
                    throw new IdempotencyKeyReusedException();
                }
                if (outcome.getSnapshot() == null) {
                    throw new ConcurrentIdempotentRequestException();
                }
                return mapper.summary(outcome.getSnapshot());
            }
        }
        final GitHubRepositoryBinding binding =
                bindings.findByProjectAndDeletedAtAfter(project, Instant.now())
                        .orElseThrow(GitHubConnectionNotFoundException::new);
        final GitHubRepositoryReadService.RepositoryHead head;
        final List<OpenSpecImportService.ImportedFile> imported;
        try {
            head =
                    github.verifyRepository(
                            binding.getAppId(),
                            binding.getInstallationId(),
                            binding.getOwner(),
                            binding.getRepository());
            if (head.repositoryId() != binding.getRepositoryId()) {
                throw new GitHubClientException(502);
            }
            imported =
                    importer.fetch(binding.getAppId(), binding.getInstallationId(), head);
        } catch (final RuntimeException failure) {
            persistence.failed(binding, safeMessage(failure));
            throw failure;
        }
        final List<PriorSpec> priors =
                priorSpecs.fetch(
                        project,
                        binding.getRepositoryId(),
                        binding.getAppId(),
                        binding.getInstallationId(),
                        binding.getOwner(),
                        binding.getRepository(),
                        head.headSha(),
                        imported);
        final OpenSpecSnapshot snapshot =
                persistence.saveSynced(
                        project,
                        binding,
                        head.headSha(),
                        head.defaultBranch(),
                        imported,
                        priors,
                        OpenSpecImportService.contentHash(imported),
                        idempotencyKey,
                        fingerprint);
        return mapper.summary(snapshot);
    }

    private String safeMessage(final RuntimeException e) {
        return e instanceof InvalidOpenSpecImportException invalid
                ? invalid.getReason()
                : "GitHub synchronization failed; check App access and try again";
    }
}
