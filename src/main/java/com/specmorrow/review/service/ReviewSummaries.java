package com.specmorrow.review.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.specmorrow.dto.ChangeReviewSummaryDto;
import com.specmorrow.dto.DecisionActorDto;
import com.specmorrow.dto.OpenSpecPriorSpecDto;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.dto.RequirementReviewDto;
import com.specmorrow.openspec.service.OpenSpecPriorSpecImportService;
import com.specmorrow.openspec.service.OpenSpecSnapshotQueryService;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.RequirementDecision;
import com.specmorrow.review.repository.ChangeRequestThreadRepository;
import com.specmorrow.review.repository.RequirementDecisionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Computes the review summaries, content versions, decisions and threads of one snapshot's source; shared by the review and thread services. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReviewSummaries {
    private static final Pattern CHANGE = Pattern.compile("^(changes/(?:archive/)?([^/]+))/.*");
    private static final Pattern BASELINE = Pattern.compile("^specs/(.+)/spec\\.md$");
    private static final Pattern ARCHIVED_DELTA = Pattern.compile("^changes/archive/([^/]+)/specs/(.+)/spec\\.md$");
    private final OpenSpecSnapshotQueryService snapshots;
    private final ProjectAccessService access;
    private final com.specmorrow.openspec.service.PullRequestQueryService pullRequests;
    private final RequirementDecisionRepository decisions;
    private final ChangeRequestThreadRepository threads;
    private final ReviewActors actors;

    /** Change and, on the default branch, baseline summaries; recording looks anchors up in both. */
    List<ChangeReviewSummaryDto> all(final String ref, final String sha, final String subject, final Long pullRequest, final Long sourceRepository) {
        final OpenSpecSnapshotDto snapshot = snapshot(ref, sha, subject, pullRequest, sourceRepository);
        return summaries(access.requireAccess(ref, subject), snapshot, pullRequest);
    }

    /** Replaces the deciding subjects with current account names; summaries alone carry subjects only (SP-RV-0007, ADR sp-032). */
    List<ChangeReviewSummaryDto> named(final List<ChangeReviewSummaryDto> summaries) {
        final Function<String, DecisionActorDto> names = actors.resolver();
        for (final ChangeReviewSummaryDto summary : summaries) {
            for (final RequirementReviewDto requirement : summary.getRequirements()) {
                if (requirement.getDecidedBy() != null) {
                    requirement.decidedBy(names.apply(requirement.getDecidedBy().getSubject()));
                }
            }
        }
        return summaries;
    }

    static boolean baseline(final String path) {
        return path.startsWith("specs/");
    }

    OpenSpecSnapshotDto snapshot(final String ref, final String sha, final String subject, final Long pullRequest, final Long sourceRepository) {
        if (pullRequest == null) {
            return snapshots.get(ref, sha, subject);
        }
        final com.specmorrow.dto.ChangePullRequestDto pr = pullRequests.revision(ref, subject, pullRequest, sha, false, sourceRepository);
        return new OpenSpecSnapshotDto().repositoryId(pr.getRepositoryId()).sourceCommitSha(pr.getHeadSha()).files(pr.getFiles());
    }

    List<ChangeReviewSummaryDto> summaries(final Project project, final OpenSpecSnapshotDto snapshot, final Long pullRequest) {
        final List<RequirementDecision> history = decisions(project, snapshot.getRepositoryId(), pullRequest);
        final Map<DecisionKey, RequirementDecision> outcomes = new LinkedHashMap<>();
        for (final RequirementDecision decision : history) {
            outcomes.putIfAbsent(key(decision.getPath(), decision.getRequirement(), decision.getContentHash()), decision);
        }
        if (pullRequest == null) {
            mergedApprovals(project, snapshot, outcomes);
        } else {
            archivedApprovals(snapshot.getFiles(), outcomes);
        }
        final Map<String, ChangeReviewSummaryDto> summaries = new LinkedHashMap<>();
        for (final OpenSpecSnapshotFileDto file : snapshot.getFiles()) {
            final Matcher spec = BASELINE.matcher(file.getPath());
            // SP-RV-0024: baseline decisions exist on the default branch only.
            if (pullRequest == null && !file.getArchived() && spec.matches()) {
                final ChangeReviewSummaryDto summary = summaries.computeIfAbsent("specs/" + spec.group(1), path -> new ChangeReviewSummaryDto()
                        .changePath(path).name(spec.group(1)).requirements(new ArrayList<>()).capabilities(new ArrayList<>(List.of(spec.group(1)))));
                RequirementAnchors.parseBaseline(file).forEach(anchor -> summary.getRequirements().add(requirement(anchor, outcomes)));
                continue;
            }
            final Matcher change = CHANGE.matcher(file.getPath());
            if ((file.getArchived() && pullRequest == null) || !change.matches() || "archive".equals(change.group(2))) {
                continue;
            }
            final ChangeReviewSummaryDto summary = summaries.computeIfAbsent(change.group(1), path -> new ChangeReviewSummaryDto()
                    .changePath(path).name(change.group(2)).requirements(new ArrayList<>()).capabilities(new ArrayList<>()));
            final String specPrefix = change.group(1) + "/specs/";
            if (file.getPath().startsWith(specPrefix) && file.getPath().endsWith("/spec.md")) {
                summary.getCapabilities().add(file.getPath().substring(specPrefix.length(), file.getPath().length() - 8));
                for (final RequirementAnchors.Anchor anchor : RequirementAnchors.parse(file)) {
                    summary.getRequirements().add(requirement(anchor, outcomes));
                }
            }
        }
        summaries.values().forEach(this::counts);
        final List<ChangeReviewSummaryDto> result = List.copyOf(summaries.values());
        final ContentVersions versions = versions(project, snapshot, pullRequest, history, threads(project, snapshot.getRepositoryId(), pullRequest), result);
        result.forEach(summary -> summary.getRequirements().forEach(item ->
                item.contentVersion(versions.of(item.getPath(), item.getRequirement(), item.getContentHash()))));
        return result;
    }

    static String activePath(final String path) {
        return path.replaceFirst("^changes/archive/(?:[0-9]{4}-[0-9]{2}-[0-9]{2}-)?", "changes/");
    }

    private void archivedApprovals(final List<OpenSpecSnapshotFileDto> files, final Map<DecisionKey, RequirementDecision> outcomes) {
        final Map<String, List<OpenSpecSnapshotFileDto>> groups = files.stream().collect(java.util.stream.Collectors.groupingBy(file -> activePath(file.getPath())));
        for (final Map.Entry<String, List<OpenSpecSnapshotFileDto>> group : groups.entrySet()) {
            if (group.getValue().size() != 1) {
                continue;
            }
            final OpenSpecSnapshotFileDto file = group.getValue().getFirst();
            if (!file.getArchived()) {
                continue;
            }
            for (final RequirementAnchors.Anchor anchor : RequirementAnchors.parse(file)) {
                final RequirementDecision decision = outcomes.get(key(group.getKey(), anchor.requirement(), anchor.contentHash()));
                if (decision != null && "APPROVED".equals(decision.getDecision())) {
                    outcomes.putIfAbsent(key(file.getPath(), anchor.requirement(), anchor.contentHash()), decision);
                }
            }
        }
    }

    private void mergedApprovals(final Project project, final OpenSpecSnapshotDto snapshot, final Map<DecisionKey, RequirementDecision> outcomes) {
        final Map<String, List<OpenSpecSnapshotFileDto>> archives = snapshot.getFiles().stream().filter(file -> ARCHIVED_DELTA.matcher(file.getPath()).matches())
                .collect(java.util.stream.Collectors.groupingBy(file -> activePath(file.getPath())));
        if (archives.isEmpty()) {
            return;
        }
        final Map<Long, List<RequirementDecision>> byPullRequest = decisions
                .findAllByProjectAndRepositoryIdAndDeletedAtAfterOrderByIdDesc(project, snapshot.getRepositoryId(), java.time.Instant.now()).stream()
                .filter(decision -> decision.getPullRequest() != null)
                .collect(java.util.stream.Collectors.groupingBy(RequirementDecision::getPullRequest));
        if (byPullRequest.isEmpty()) {
            return;
        }
        for (final com.specmorrow.dto.ChangePullRequestDto pr : pullRequests.mergedInto(project, snapshot)) {
            final Map<DecisionKey, RequirementDecision> reviewed = new LinkedHashMap<>();
            for (final RequirementDecision decision : byPullRequest.getOrDefault(pr.getNumber(), List.of())) {
                reviewed.putIfAbsent(key(decision.getPath(), decision.getRequirement(), decision.getContentHash()), decision);
            }
            archivedApprovals(pr.getFiles(), reviewed);
            for (final OpenSpecSnapshotFileDto file : pr.getFiles()) {
                final List<OpenSpecSnapshotFileDto> matches = archives.getOrDefault(activePath(file.getPath()), List.of());
                if (matches.size() != 1 || (file.getArchived() && !matches.getFirst().getPath().equals(file.getPath()))) {
                    continue;
                }
                final OpenSpecSnapshotFileDto archive = matches.getFirst();
                final Matcher path = ARCHIVED_DELTA.matcher(archive.getPath());
                if (!path.matches()) {
                    continue;
                }
                final List<RequirementAnchors.Anchor> archived = RequirementAnchors.parse(archive);
                for (final RequirementAnchors.Anchor anchor : RequirementAnchors.parse(file)) {
                    final RequirementDecision decision = reviewed.get(key(file.getPath(), anchor.requirement(), anchor.contentHash()));
                    if (decision != null && "APPROVED".equals(decision.getDecision())
                            && ("ADDED".equals(anchor.operation()) || "MODIFIED".equals(anchor.operation()))
                            && archived.stream().anyMatch(a -> a.requirement().equals(anchor.requirement()) && a.contentHash().equals(anchor.contentHash())
                                    && a.operation().equals(anchor.operation()))) {
                        outcomes.putIfAbsent(key("specs/" + path.group(2) + "/spec.md", anchor.requirement(), anchor.contentHash()), decision);
                    }
                }
            }
        }
    }

    /** Content numbers for one source; the audit trail, thread listing and summaries share them (SP-RV-0035). */
    ContentVersions versions(final Project project, final OpenSpecSnapshotDto snapshot, final Long pullRequest, final List<ChangeReviewSummaryDto> summaries) {
        return versions(project, snapshot, pullRequest, decisions(project, snapshot.getRepositoryId(), pullRequest),
                threads(project, snapshot.getRepositoryId(), pullRequest), summaries);
    }

    private ContentVersions versions(final Project project, final OpenSpecSnapshotDto snapshot, final Long pullRequest, final List<RequirementDecision> decisions,
            final List<ChangeRequestThread> threads, final List<ChangeReviewSummaryDto> summaries) {
        final Map<List<String>, String> current = new java.util.HashMap<>();
        summaries.forEach(summary -> summary.getRequirements().forEach(item -> current.put(List.of(item.getPath(), item.getRequirement()), item.getContentHash())));
        final Map<List<String>, String> currentWords = new java.util.HashMap<>();
        snapshot.getFiles().stream().filter(file -> !file.getArchived() && baseline(file.getPath())).forEach(file -> RequirementAnchors.parseBaseline(file)
                .forEach(anchor -> currentWords.put(List.of(anchor.path(), anchor.requirement()), RequirementAnchors.words(anchor.content()))));
        // Prior specs are stored for default-branch snapshots only (sp-028).
        return ContentVersions.of(decisions, threads, current, pullRequest == null ? archived(project, snapshot) : List.of(), currentWords);
    }

    /** Each baseline spec's first text, then each archived change's prior and added or modified text of every requirement its deltas touch, in archive order (SP-RV-0035). */
    private List<ContentVersions.Archived> archived(final Project project, final OpenSpecSnapshotDto snapshot) {
        final Map<String, List<OpenSpecSnapshotFileDto>> deltas = new java.util.TreeMap<>();
        for (final OpenSpecSnapshotFileDto file : snapshot.getFiles()) {
            final Matcher delta = ARCHIVED_DELTA.matcher(file.getPath());
            if (delta.matches()) {
                deltas.computeIfAbsent(delta.group(1), key -> new ArrayList<>()).add(file);
            }
        }
        final Map<String, List<OpenSpecPriorSpecDto>> priors = snapshots.priorSpecsForSnapshot(project, snapshot.getSourceCommitSha());
        final List<ContentVersions.Archived> result = new ArrayList<>();
        int order = 0;
        // SP-RV-0050: each baseline spec as first committed opens the timeline.
        for (final OpenSpecPriorSpecDto initial : priors.getOrDefault(OpenSpecPriorSpecImportService.INITIAL, List.of())) {
            if (initial.getContent() != null) {
                for (final RequirementAnchors.Anchor anchor : RequirementAnchors.parseBaseline(new OpenSpecSnapshotFileDto().path(initial.getPath()).content(initial.getContent()))) {
                    result.add(new ContentVersions.Archived(initial.getPath(), anchor.requirement(), anchor.contentHash(), RequirementAnchors.words(anchor.content()),
                            java.time.Instant.EPOCH, order++));
                }
            }
        }
        for (final Map.Entry<String, List<OpenSpecSnapshotFileDto>> archive : deltas.entrySet()) {
            final java.time.Instant at = archiveDate(archive.getKey());
            for (final OpenSpecSnapshotFileDto file : archive.getValue()) {
                final Matcher delta = ARCHIVED_DELTA.matcher(file.getPath());
                delta.matches();
                final String path = "specs/" + delta.group(2) + "/spec.md";
                final List<RequirementAnchors.Anchor> written = RequirementAnchors.parse(file).stream()
                        .filter(anchor -> "ADDED".equals(anchor.operation()) || "MODIFIED".equals(anchor.operation())).toList();
                final Map<String, RequirementAnchors.Anchor> before = new java.util.HashMap<>();
                priors.getOrDefault(archive.getKey(), List.of()).stream().filter(prior -> prior.getPath().equals(path) && prior.getContent() != null)
                        .forEach(prior -> RequirementAnchors.parseBaseline(new OpenSpecSnapshotFileDto().path(path).content(prior.getContent()))
                                .forEach(anchor -> before.put(anchor.requirement(), anchor)));
                for (final RequirementAnchors.Anchor anchor : written) {
                    final RequirementAnchors.Anchor prior = before.get(anchor.requirement());
                    if (prior != null) {
                        result.add(new ContentVersions.Archived(path, anchor.requirement(), prior.contentHash(), RequirementAnchors.words(prior.content()), at, order++));
                    }
                    result.add(new ContentVersions.Archived(path, anchor.requirement(), anchor.contentHash(), RequirementAnchors.words(anchor.content()), at, order++));
                }
            }
        }
        return result;
    }

    /** Start of the archive folder's date, or the epoch when the folder has no date prefix. */
    private static java.time.Instant archiveDate(final String archive) {
        try {
            return java.time.LocalDate.parse(archive.substring(0, Math.min(10, archive.length()))).atStartOfDay(java.time.ZoneOffset.UTC).toInstant();
        } catch (final java.time.format.DateTimeParseException undated) {
            return java.time.Instant.EPOCH;
        }
    }

    /** Live decisions of one source, newest first. */
    List<RequirementDecision> decisions(final Project project, final long repositoryId, final Long pullRequest) {
        return decisions.findAllByProjectAndRepositoryIdAndDeletedAtAfterOrderByIdDesc(project, repositoryId, java.time.Instant.now()).stream()
                .filter(decision -> java.util.Objects.equals(decision.getPullRequest(), pullRequest)).toList();
    }

    /** Live threads of one source. */
    List<ChangeRequestThread> threads(final Project project, final long repositoryId, final Long pullRequest) {
        return threads.findAllByProjectAndRepositoryIdAndDeletedAtAfter(project, repositoryId, java.time.Instant.now()).stream()
                .filter(thread -> java.util.Objects.equals(thread.getPullRequest(), pullRequest)).toList();
    }

    private RequirementReviewDto requirement(final RequirementAnchors.Anchor anchor, final Map<DecisionKey, RequirementDecision> outcomes) {
        final RequirementDecision latest = outcomes.get(key(anchor.path(), anchor.requirement(), anchor.contentHash()));
        final RequirementReviewDto requirement = new RequirementReviewDto().path(anchor.path()).requirement(anchor.requirement())
                .contentHash(anchor.contentHash()).decision(RequirementReviewDto.DecisionEnum.fromValue(
                        latest == null ? "PENDING" : latest.getDecision()));
        if (latest != null) {
            requirement.sourcePullRequest(latest.getPullRequest()).decidedBy(new DecisionActorDto().subject(latest.getDecidedBy()).displayName(latest.getDecidedBy())).decidedAt(latest.getCreatedAt()).reason(latest.getReason())
                    .importSource(latest.getImportSource()).externalDecidedAt(latest.getExternalDecidedAt())
                    .carriedForward(latest.getCarriedFromHash() == null ? null : true);
        }
        return requirement;
    }

    private record DecisionKey(String path, String requirement, String hash) { }

    private DecisionKey key(final String path, final String requirement, final String hash) {
        return new DecisionKey(path, requirement, hash);
    }

    private void counts(final ChangeReviewSummaryDto summary) {
        final int approved = count(summary, RequirementReviewDto.DecisionEnum.APPROVED);
        final int rejected = count(summary, RequirementReviewDto.DecisionEnum.REJECTED);
        final int requested = count(summary, RequirementReviewDto.DecisionEnum.CHANGES_REQUESTED);
        final int total = summary.getRequirements().size();
        final int recorded = approved + rejected + requested;
        String status = recorded == 0 ? "NOT_STARTED" : "IN_REVIEW";
        if (recorded > 0 && recorded == total) {
            status = approved == total ? "APPROVED" : rejected == total ? "REJECTED" : requested == total ? "CHANGES_REQUESTED" : "MIXED";
        }
        summary.total(total).recorded(recorded).approved(approved).rejected(rejected).changesRequested(requested)
                .pending(total - recorded).status(ChangeReviewSummaryDto.StatusEnum.fromValue(status));
    }

    private int count(final ChangeReviewSummaryDto summary, final RequirementReviewDto.DecisionEnum decision) {
        return (int) summary.getRequirements().stream().filter(item -> item.getDecision() == decision).count();
    }
}
