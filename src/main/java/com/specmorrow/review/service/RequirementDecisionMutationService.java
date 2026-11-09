package com.specmorrow.review.service;

import java.time.Instant;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

import com.specmorrow.account.AccountDirectory;
import com.specmorrow.account.AccountDirectory.Person;
import com.specmorrow.common.exception.IdempotencyKeyReusedException;
import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.service.IdempotencyClaimService;
import com.specmorrow.common.service.IdempotencyClaimService.Claim;
import com.specmorrow.dto.ChangeReviewSummaryDto;
import com.specmorrow.dto.DecisionImportRecordResultDto.ClassificationEnum;
import com.specmorrow.dto.DecisionImportRequest;
import com.specmorrow.dto.DecisionImportResultDto;
import com.specmorrow.dto.DecisionImportReviewer;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.RecordRequirementDecisionRequest;
import com.specmorrow.dto.RequirementReviewDto;
import com.specmorrow.openspec.service.OpenSpecSnapshotQueryService;
import com.specmorrow.project.configuration.ProjectIdempotencyProperties;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.DecisionOperationOutcome;
import com.specmorrow.review.entity.ExternalReviewer;
import com.specmorrow.review.entity.RequirementDecision;
import com.specmorrow.review.exception.ChangeRequestInvalidException;
import com.specmorrow.review.exception.DecisionReasonRequiredException;
import com.specmorrow.review.repository.ChangeRequestMessageRepository;
import com.specmorrow.review.repository.DecisionOperationOutcomeRepository;
import com.specmorrow.review.repository.ExternalReviewerRepository;
import com.specmorrow.review.repository.RequirementDecisionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Records decisions on requirements, one at a time or as an import of matched external records with their reviewer mappings in
 * one transaction; see openspec/specs/review/spec.md (SP-RV-0020, SP-RV-0021).
 */
@Service
@Transactional
@RequiredArgsConstructor
public class RequirementDecisionMutationService {
    static final String UNKNOWN_ACCOUNT = "A reviewer mapping names an unknown account";
    private final IdempotencyClaimService claims;
    private final DecisionOperationOutcomeRepository outcomes;
    private final ProjectIdempotencyProperties idempotencyProperties;
    private final JsonMapper json;
    private final ReviewSummaries reviews;
    private final ProjectAccessService access;
    private final OpenSpecSnapshotQueryService snapshots;
    private final com.specmorrow.openspec.service.PullRequestQueryService pullRequests;
    private final RequirementDecisionRepository decisions;
    private final ChangeRequestThreadMutationService threads;
    private final MessageMentionWriter mentions;
    private final ApplicationEventPublisher events;
    private final DecisionImportClassifier classifier;
    private final RequirementDecisionQueryService preview;
    private final ExternalReviewerRepository reviewers;
    private final ChangeRequestMessageRepository messages;
    private final AccountDirectory accounts;

    public ChangeReviewSummaryDto record(final String ref, final String sha, final String subject,
            final RecordRequirementDecisionRequest request, final String idempotencyKey) {
        return record(ref, sha, subject, request, idempotencyKey, null, null);
    }

    public ChangeReviewSummaryDto record(final String ref, final String sha, final String subject,
            final RecordRequirementDecisionRequest request, final String idempotencyKey, final Long pullRequest, final Long sourceRepository) {
        final String reason = reason(request);
        ChangeRequestThreadMutationService.checkOutcome(request);
        final Project project = access.requireMember(ref, subject);
        final OpenSpecSnapshotDto snapshot;
        if (pullRequest == null) {
            snapshot = snapshots.get(ref, sha, subject);
        } else {
            final com.specmorrow.dto.ChangePullRequestDto pr = pullRequests.revision(ref, subject, pullRequest, sha, true, sourceRepository);
            snapshot = new OpenSpecSnapshotDto().repositoryId(pr.getRepositoryId()).sourceCommitSha(pr.getHeadSha()).files(pr.getFiles());
        }
        final String fingerprint = idempotencyKey == null ? null
                : ContentFingerprint.hmacSha256Hex(idempotencyProperties.getPepper(), json.writeValueAsString(request));
        final Claim claim = claims.claim(idempotencyKey, "review:decision", fingerprint);
        if (claim.isReplay()) {
            final DecisionOperationOutcome outcome = outcomes.findById(claim.claimedId()).orElseThrow(ProjectNotFoundException::new);
            if (!outcome.getProject().equals(project) || !outcome.getSourceCommitSha().equals(sha) || !outcome.getSubject().equals(subject) || !java.util.Objects.equals(outcome.getPullRequest(), pullRequest) || !java.util.Objects.equals(outcome.getSourceRepository(), sourceRepository)) {
                throw new ProjectNotFoundException();
            }
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            return reviews.named(java.util.List.of(json.readValue(outcome.getResponse(), ChangeReviewSummaryDto.class))).getFirst();
        }
        final ChangeReviewSummaryDto review = reviews.all(ref, sha, subject, pullRequest, sourceRepository).stream()
                .filter(item -> item.getRequirements().stream().anyMatch(anchor -> matches(anchor, request)))
                .findFirst().orElseThrow(ProjectNotFoundException::new);
        final RequirementReviewDto anchor = review.getRequirements().stream().filter(item -> matches(item, request)).findFirst().orElseThrow(ProjectNotFoundException::new);
        // Checked after the claim, as on the thread writes: a replay returns what was saved, and a refusal rolls the claim back.
        final List<MessageMentionWriter.Resolved> mentioned = mentions.resolve(project, reason, request.getMentions());
        final Person requester = request.getRequester() == null || request.getRequester().equals(subject) ? null : mentions.requester(project, request.getRequester());
        final RequirementDecision decision = new RequirementDecision(project, snapshot.getRepositoryId(), anchor.getPath(), anchor.getRequirement(), anchor.getContentHash(), request.getDecision().getValue(), subject);
        decision.setPullRequest(pullRequest);
        decision.setReason(reason);
        decisions.saveAndFlush(decision);
        if (request.getDecision() == RecordRequirementDecisionRequest.DecisionEnum.CHANGES_REQUESTED) {
            threads.open(decision, snapshot, request.getQuote(), request.getSuggestion(), mentioned, requester);
        }
        final List<ChangeReviewSummaryDto> after = reviews.all(ref, sha, subject, pullRequest, sourceRepository);
        final ChangeReviewSummaryDto updated = after.stream().filter(item -> item.getChangePath().equals(review.getChangePath())).findFirst().orElseThrow(ProjectNotFoundException::new);
        if (pullRequest != null) {
            publishWhenApproved(project, snapshot.getRepositoryId(), pullRequest, snapshot.getSourceCommitSha(), after);
        }
        if (claim.claimedId() != null) {
            final DecisionOperationOutcome outcome = new DecisionOperationOutcome(claim.claimedId(), project, sha, subject, json.writeValueAsString(updated));
            outcome.setPullRequest(pullRequest);
            outcome.setSourceRepository(sourceRepository);
            outcomes.save(outcome);
        }
        // Stored with subjects only, so a replay also shows current names.
        return reviews.named(java.util.List.of(updated)).getFirst();
    }

    // SP-RV-0057: published with the decision, so the GitHub approval is delivered only if the decision commits.
    private void publishWhenApproved(final Project project, final long repositoryId, final long pullRequest, final String headSha,
            final List<ChangeReviewSummaryDto> changes) {
        final boolean approved = changes.stream().anyMatch(change -> !change.getRequirements().isEmpty())
                && changes.stream().flatMap(change -> change.getRequirements().stream())
                        .allMatch(requirement -> requirement.getDecision() == RequirementReviewDto.DecisionEnum.APPROVED);
        if (approved) {
            events.publishEvent(new PullRequestChangesApproved(project.getId(), repositoryId, pullRequest, headSha, changes.stream()
                    .filter(change -> !change.getRequirements().isEmpty())
                    .map(change -> new PullRequestChangesApproved.Change(change.getName(), change.getRequirements().stream()
                            .map(requirement -> new PullRequestChangesApproved.Approval(requirement.getRequirement(), requirement.getDecidedBy().getSubject()))
                            .toList()))
                    .toList()));
        }
    }

    // SP-RV-0010: checked before the idempotency claim so an invalid request never consumes a key.
    private static String reason(final RecordRequirementDecisionRequest request) {
        final String reason = request.getReason() == null || request.getReason().isBlank() ? null : request.getReason().strip();
        if (reason == null && request.getDecision() != RecordRequirementDecisionRequest.DecisionEnum.APPROVED) {
            throw new DecisionReasonRequiredException();
        }
        return reason;
    }

    private boolean matches(final RequirementReviewDto anchor, final RecordRequirementDecisionRequest request) {
        return anchor.getPath().equals(request.getPath()) && anchor.getRequirement().equals(request.getRequirement());
    }

    /** Saves reviewer mappings and imports matched external records in one transaction (SP-RV-0020, SP-RV-0021). */
    public DecisionImportResultDto commitImport(final String ref, final String sha, final String subject, final DecisionImportRequest request,
            final String idempotencyKey, final Long pullRequest, final Long sourceRepository) {
        final OpenSpecSnapshotDto snapshot = reviews.snapshot(ref, sha, subject, pullRequest, sourceRepository);
        final Project project = access.requireAccess(ref, subject);
        // Checked before the idempotency claim so an invalid request never consumes a key.
        for (final DecisionImportReviewer reviewer : request.getReviewers() == null ? List.<DecisionImportReviewer>of() : request.getReviewers()) {
            accounts.displayName(reviewer.getAccountId()).orElseThrow(() -> new ChangeRequestInvalidException(UNKNOWN_ACCOUNT));
        }
        final String fingerprint = idempotencyKey == null ? null
                : ContentFingerprint.hmacSha256Hex(idempotencyProperties.getPepper(), json.writeValueAsString(request));
        final Claim claim = claims.claim(idempotencyKey, "review:decision-import", fingerprint);
        if (claim.isReplay()) {
            final DecisionOperationOutcome outcome = outcomes.findById(claim.claimedId()).orElseThrow(ProjectNotFoundException::new);
            if (!outcome.getProject().equals(project) || !outcome.getSourceCommitSha().equals(sha) || !outcome.getSubject().equals(subject)
                    || !Objects.equals(outcome.getPullRequest(), pullRequest) || !Objects.equals(outcome.getSourceRepository(), sourceRepository)) {
                throw new ProjectNotFoundException();
            }
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            return json.readValue(outcome.getResponse(), DecisionImportResultDto.class);
        }
        save(request);
        final Map<String, String> mapping = preview.mapping(request);
        final List<DecisionImportClassifier.Row> rows = classifier.classify(project, snapshot, pullRequest, request.getSource(), request.getRecords(), mapping,
                Boolean.TRUE.equals(request.getCarryForward()));
        final Set<String> unverified = request.getIncludeUnverified() == null ? Set.of() : Set.copyOf(request.getIncludeUnverified());
        final Set<String> imported = new HashSet<>();
        for (final DecisionImportClassifier.Row row : rows) {
            if (row.classification() == ClassificationEnum.MATCHED || row.classification() == ClassificationEnum.HISTORICAL
                    || row.classification() == ClassificationEnum.CONTENT_UNVERIFIED && unverified.contains(row.record().getRequirementId())) {
                write(project, snapshot, pullRequest, request.getSource(), row, mapping);
                imported.add(row.key());
            } else if (row.classification() == ClassificationEnum.ALREADY_IMPORTED && row.carriedFrom() != null) {
                copy(project, snapshot, pullRequest, request.getSource(), row);
                imported.add(row.key());
            }
        }
        final DecisionImportResultDto result = preview.result(rows, mapping, imported);
        if (claim.claimedId() != null) {
            final DecisionOperationOutcome outcome = new DecisionOperationOutcome(claim.claimedId(), project, sha, subject, json.writeValueAsString(result));
            outcome.setPullRequest(pullRequest);
            outcome.setSourceRepository(sourceRepository);
            outcomes.save(outcome);
        }
        return result;
    }

    private void save(final DecisionImportRequest request) {
        if (request.getReviewers() == null) {
            return;
        }
        final Map<String, ExternalReviewer> saved = new HashMap<>();
        reviewers.findAllBySourceAndDeletedAtAfter(request.getSource(), Instant.now()).forEach(item -> saved.put(item.getName(), item));
        for (final DecisionImportReviewer reviewer : request.getReviewers()) {
            final ExternalReviewer existing = saved.get(reviewer.getName().strip());
            if (existing == null) {
                saved.put(reviewer.getName().strip(), reviewers.save(new ExternalReviewer(request.getSource(), reviewer.getName().strip(), reviewer.getAccountId())));
            } else if (!existing.getAccountSubject().equals(reviewer.getAccountId())) {
                existing.setAccountSubject(reviewer.getAccountId());
            }
        }
        reviewers.flush();
    }

    // SP-RV-0034: the stored decision again on the current text; it keeps its thread, so no second one opens.
    private void copy(final Project project, final OpenSpecSnapshotDto snapshot, final Long pullRequest, final String source,
            final DecisionImportClassifier.Row row) {
        final RequirementDecision stored = row.imported();
        final RequirementDecision decision = new RequirementDecision(project, snapshot.getRepositoryId(), row.target().anchor().getPath(),
                row.target().anchor().getRequirement(), row.target().anchor().getContentHash(), stored.getDecision(), stored.getDecidedBy());
        decision.setPullRequest(pullRequest);
        decision.setReason(stored.getReason());
        decision.setImported(source, row.key() + DecisionImportClassifier.CARRIED, stored.getExternalDecidedAt(), stored.getExternalActorName());
        decision.setCarriedFromHash(stored.getContentHash());
        decisions.saveAndFlush(decision);
    }

    // SP-RV-0021: written like a decision recorded in Specmorrow, but attributed to the mapped member (ADR sp-030).
    private void write(final Project project, final OpenSpecSnapshotDto snapshot, final Long pullRequest, final String source,
            final DecisionImportClassifier.Row row, final Map<String, String> mapping) {
        final DecisionImportClassifier.Outcome outcome = row.outcome();
        final String actor = mapping.get(outcome.actor());
        final RequirementDecision decision = new RequirementDecision(project, snapshot.getRepositoryId(), row.target().anchor().getPath(),
                row.target().anchor().getRequirement(), row.target().anchor().getContentHash(), outcome.decision().getValue(), actor);
        decision.setPullRequest(pullRequest);
        decision.setReason(outcome.reason());
        decision.setImported(source, row.key(), outcome.decidedAt(), outcome.actor());
        if (row.carriedFrom() != null) {
            decision.setCarriedFromHash(row.carriedFrom().anchor().getContentHash());
        }
        decisions.saveAndFlush(decision);
        if (outcome.decision() == com.specmorrow.dto.DecisionImportRecordResultDto.DecisionEnum.CHANGES_REQUESTED) {
            // SP-RV-0033: a carried-forward request keeps the reviewed text, so its thread reads as outdated.
            final String requested = row.carriedFrom() == null ? row.target().content() : row.carriedFrom().content();
            final ChangeRequestThread thread = threads.open(decision, requested, null, null);
            if (outcome.responder() != null) {
                final String responder = mapping.get(outcome.responder());
                messages.save(new ChangeRequestMessage(thread, "REPLY", outcome.response(), null, responder, null));
            }
        }
    }
}
