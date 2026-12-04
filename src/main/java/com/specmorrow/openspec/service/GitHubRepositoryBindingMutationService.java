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
import com.specmorrow.common.service.IdempotencyClaimService;
import com.specmorrow.common.service.IdempotencyClaimService.Claim;
import com.specmorrow.dto.GitHubConnectionDto;
import com.specmorrow.dto.GitHubConnectionRequest;
import com.specmorrow.infra.configuration.github.GitHubInstallationTokenService;
import com.specmorrow.infra.configuration.github.GitHubRepositoryReadService;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.entity.OpenSpecOperationOutcome;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec.PriorSpec;
import com.specmorrow.openspec.exception.GitHubConnectionNotFoundException;
import com.specmorrow.openspec.exception.InvalidOpenSpecImportException;
import com.specmorrow.openspec.mapper.OpenSpecSnapshotMapper;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.openspec.repository.OpenSpecOperationOutcomeRepository;
import com.specmorrow.project.configuration.ProjectIdempotencyProperties;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@RequiredArgsConstructor
@Transactional
public class GitHubRepositoryBindingMutationService {
    private final ProjectAccessService access;
    private final GitHubRepositoryBindingRepository bindings;
    private final GitHubRepositoryReadService github;
    private final GitHubInstallationTokenService installationTokens;
    private final OpenSpecImportService importer;
    private final OpenSpecPriorSpecImportService priorSpecs;
    private final OpenSpecSnapshotPersistenceService persistence;
    private final OpenSpecSnapshotMapper mapper;
    private final IdempotencyKeyRepository idempotencyKeys;
    private final IdempotencyClaimService claims;
    private final OpenSpecOperationOutcomeRepository outcomes;
    private final ProjectIdempotencyProperties idempotencyProperties;
    private final JsonMapper jsonMapper;

    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public GitHubConnectionDto connect(
            final String ref,
            final GitHubConnectionRequest request,
            final String subject,
            final boolean admin,
            final String idempotencyKey) {
        final Project project = access.requireMembershipManager(ref, subject, admin);
        final String fingerprint =
                idempotencyKey == null
                        ? null
                        : ContentFingerprint.hmacSha256Hex(
                                idempotencyProperties.getPepper(),
                                jsonMapper.writeValueAsString(request));
        if (idempotencyKey != null) {
            final Optional<IdempotencyKey> existing =
                    idempotencyKeys.findByIdempotencyKeyAndOperation(
                            idempotencyKey, "project:connect-github");
            if (existing.isPresent()) {
                final OpenSpecOperationOutcome outcome =
                        outcomes.findByIdAndProject_Id(existing.get().getId(), project.getId())
                                .orElseThrow(ProjectNotFoundException::new);
                if (!Objects.equals(
                        existing.get().getContentFingerprint(), fingerprint)) {
                    throw new IdempotencyKeyReusedException();
                }
                if (outcome.getBinding() == null) {
                    throw new ConcurrentIdempotentRequestException();
                }
                return mapper.connection(outcome.getBinding());
            }
        }
        final String appId = request.getAppId().trim();
        final String owner = request.getOwner().trim();
        final String repository = request.getRepository().trim();
        final long installationId = installationTokens.installationId(appId, owner, repository);
        final GitHubRepositoryReadService.RepositoryHead head =
                github.verifyRepository(appId, installationId, owner, repository);
        final List<OpenSpecImportService.ImportedFile> files;
        try {
            files = importer.fetch(appId, installationId, head);
        } catch (final InvalidOpenSpecImportException failure) {
            final GitHubRepositoryBinding existing =
                    bindings.findByProjectAndDeletedAtAfter(project, Instant.now()).orElse(null);
            if (existing != null) {
                throw failure;
            }
            final GitHubRepositoryBinding failed =
                    persistence.saveFailedFirst(
                            project,
                            appId,
                            installationId,
                            head.repositoryId(),
                            head.owner(),
                            head.repository(),
                            head.defaultBranch(),
                            failure.getReason());
            return mapper.connection(failed);
        }
        final GitHubRepositoryBinding existing =
                bindings.findByProjectAndDeletedAtAfter(project, Instant.now()).orElse(null);
        final String hash = OpenSpecImportService.contentHash(files);
        final List<PriorSpec> priors = priorSpecs.fetch(
                project, head.repositoryId(), appId, installationId, owner, repository, head.headSha(), files);
        final GitHubRepositoryBinding saved =
                persistence.replaceClaimed(
                        project,
                        existing,
                        appId,
                        installationId,
                        head.repositoryId(),
                        head.owner(),
                        head.repository(),
                        head.defaultBranch(),
                        head.headSha(),
                        files,
                        priors,
                        hash,
                        idempotencyKey,
                        fingerprint);
        return mapper.connection(saved);
    }

    public void disconnect(final String ref, final String subject, final boolean admin, final String idempotencyKey) {
        final Project project = access.requireMembershipManager(ref, subject, admin);
        final Claim claim =
                claims.claim(
                        idempotencyKey,
                        "project:disconnect-github",
                        idempotencyKey == null
                                ? null
                                : ContentFingerprint.hmacSha256Hex(
                                        idempotencyProperties.getPepper(), "disconnect"));
        if (claim.isReplay()) {
            outcomes.findByIdAndProject_Id(claim.claimedId(), project.getId())
                    .orElseThrow(ProjectNotFoundException::new);
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            return;
        }
        final GitHubRepositoryBinding binding =
                bindings.findByProjectAndDeletedAtAfter(project, Instant.now())
                        .orElseThrow(GitHubConnectionNotFoundException::new);
        persistence.disconnect(binding);
        if (claim.claimedId() != null) {
            persistence.outcome(claim.claimedId(), project, null, null);
        }
    }
}
