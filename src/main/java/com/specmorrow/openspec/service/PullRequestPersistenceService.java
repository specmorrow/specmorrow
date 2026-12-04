package com.specmorrow.openspec.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import com.specmorrow.common.exception.IdempotencyKeyReusedException;
import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.service.IdempotencyClaimService;
import com.specmorrow.dto.ChangePullRequestCollectionDto;
import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.entity.PullRequestRevision;
import com.specmorrow.openspec.entity.PullRequestSyncOutcome;
import com.specmorrow.openspec.entity.PullRequestSyncState;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.openspec.repository.PullRequestRevisionRepository;
import com.specmorrow.openspec.repository.PullRequestSyncOutcomeRepository;
import com.specmorrow.openspec.repository.PullRequestSyncStateRepository;
import com.specmorrow.project.exception.ProjectNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

@Service
@Transactional(timeout = 30)
@RequiredArgsConstructor
public class PullRequestPersistenceService {
    private final GitHubRepositoryBindingRepository bindings;
    private final PullRequestSyncStateRepository states;
    private final PullRequestRevisionRepository revisions;
    private final PullRequestSyncOutcomeRepository outcomes;
    private final IdempotencyClaimService claims;
    private final JsonMapper json;
    private final com.specmorrow.openspec.mapper.PullRequestMapper mapper;

    @Transactional(readOnly = true, timeout = 30)
    public ChangePullRequestCollectionDto read(final Long bindingId) {
        return states.findByBindingIdAndDeletedAtAfter(bindingId, Instant.now()).map(state -> mapper.collection(state, json)).orElseGet(this::empty);
    }

    public ChangePullRequestCollectionDto publish(final GitHubRepositoryBinding binding,
            final List<ChangePullRequestDto> imported, final Instant started, final Runnable deadline,
            final String subject, final String key) {
        deadline.run();
        bindings.lockActiveById(binding.getId(), Instant.now()).orElseThrow(ProjectNotFoundException::new);
        final PullRequestSyncState state = state(binding.getId());
        for (final ChangePullRequestDto pr : imported) {
            // An errored entry is not a complete import of its head (SP-O-0012).
            if (pr.getError() == null && revisions.findByBindingIdAndNumberAndHeadShaAndDeletedAtAfter(binding.getId(), pr.getNumber(), pr.getHeadSha(), Instant.now()).isEmpty()) {
                revisions.save(new PullRequestRevision(binding.getId(), pr.getNumber(), pr.getHeadSha(), json.writeValueAsString(pr)));
            }
        }
        final ChangePullRequestCollectionDto collection = new ChangePullRequestCollectionDto().available(true)
                .lastAttemptAt(time(started)).lastSuccessfulAt(time(Instant.now())).pullRequests(imported);
        state.setPayload(json.writeValueAsString(collection));
        state.setLastAttemptAt(started);
        state.setLastSuccessfulAt(collection.getLastSuccessfulAt());
        state.setError(null);
        state.setRetryAfter(null);
        states.saveAndFlush(state);
        if (key != null) {
            final IdempotencyClaimService.Claim claim = claims.claim(key, "openspec:pr-sync", ContentFingerprint.sha256Hex("sync"));
            if (claim.isReplay()) {
                final PullRequestSyncOutcome old = outcomes.findByClaimIdAndDeletedAtAfter(claim.claimedId(), Instant.now()).orElseThrow(ProjectNotFoundException::new);
                checkScope(old, binding.getProject().getId(), subject);
                if (claim.contentMismatch()) {
                    throw new IdempotencyKeyReusedException();
                }
                return json.readValue(old.getPayload(), ChangePullRequestCollectionDto.class);
            }
            outcomes.save(new PullRequestSyncOutcome(claim.claimedId(), binding.getProject().getId(), subject, json.writeValueAsString(collection)));
        }
        deadline.run();
        return collection;
    }

    public void failed(final Long bindingId, final Instant started, final String error, final Instant retryAfter) {
        if (bindings.findByIdAndDeletedAtAfter(bindingId, Instant.now()).isPresent()) {
            final PullRequestSyncState state = state(bindingId);
            state.setLastAttemptAt(started);
            state.setError(error);
            state.setRetryAfter(retryAfter);
            states.save(state);
        }
    }

    @Transactional(readOnly = true, timeout = 30)
    public ChangePullRequestDto revision(final Long bindingId, final Long number, final String sha) {
        return json.readValue(revisions.findByBindingIdAndNumberAndHeadShaAndDeletedAtAfter(bindingId, number, sha, Instant.now())
                .orElseThrow(ProjectNotFoundException::new).getPayload(), ChangePullRequestDto.class);
    }

    private void checkScope(final PullRequestSyncOutcome outcome, final Long projectId, final String subject) {
        if (!Objects.equals(outcome.getProjectId(), projectId) || !Objects.equals(outcome.getSubject(), subject)) {
            throw new ProjectNotFoundException();
        }
    }

    private PullRequestSyncState state(final Long bindingId) {
        return states.findByBindingIdAndDeletedAtAfter(bindingId, Instant.now())
                .orElseGet(() -> new PullRequestSyncState(bindingId, null, null, null, null));
    }

    private ChangePullRequestCollectionDto empty() {
        return new ChangePullRequestCollectionDto().available(false).pullRequests(new ArrayList<>());
    }

    private Instant time(final Instant value) {
        return value;
    }
}
