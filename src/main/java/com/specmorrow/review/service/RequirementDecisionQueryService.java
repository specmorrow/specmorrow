package com.specmorrow.review.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import com.specmorrow.account.AccountDirectory;
import com.specmorrow.dto.ChangeReviewSummaryDto;
import com.specmorrow.dto.DecisionActorDto;
import com.specmorrow.dto.DecisionEventDto;
import com.specmorrow.dto.DecisionImportRecordResultDto;
import com.specmorrow.dto.DecisionImportRequest;
import com.specmorrow.dto.DecisionImportResultDto;
import com.specmorrow.dto.DecisionImportReviewer;
import com.specmorrow.dto.DecisionImportReviewerDto;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.dto.RequirementVersionChangeDto;
import com.specmorrow.dto.RequirementVersionCommitDto;
import com.specmorrow.dto.RequirementVersionDto;
import com.specmorrow.openspec.service.OpenSpecSnapshotQueryService;
import com.specmorrow.openspec.service.SpecFileHistory;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.ExternalReviewer;
import com.specmorrow.review.entity.RequirementDecision;
import com.specmorrow.review.repository.ExternalReviewerRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads the decisions recorded on requirements: review summaries, a change's audit trail, a requirement's content versions
 * (SP-RV-0036, SP-RV-0044) and a decision-import preview that writes nothing (SP-RV-0017); see openspec/specs/review/spec.md.
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class RequirementDecisionQueryService {
    private final ReviewSummaries reviews;
    private final ProjectAccessService access;
    private final ReviewActors actors;
    private final OpenSpecSnapshotQueryService snapshots;
    private final SpecFileHistory specHistory;
    private final DecisionImportClassifier classifier;
    private final ExternalReviewerRepository reviewers;
    private final AccountDirectory accounts;

    public List<ChangeReviewSummaryDto> list(final String ref, final String sha, final String subject) {
        return list(ref, sha, subject, null, null);
    }

    public List<ChangeReviewSummaryDto> list(final String ref, final String sha, final String subject, final Long pullRequest, final Long sourceRepository) {
        return reviews.named(reviews.all(ref, sha, subject, pullRequest, sourceRepository).stream().filter(item -> !ReviewSummaries.baseline(item.getChangePath())).toList());
    }

    /** One summary per baseline capability of a default-branch snapshot, keyed {@code specs/<capability>} (SP-RV-0025). */
    public List<ChangeReviewSummaryDto> listBaseline(final String ref, final String sha, final String subject) {
        return reviews.named(reviews.all(ref, sha, subject, null, null).stream().filter(item -> ReviewSummaries.baseline(item.getChangePath())).toList());
    }

    public List<DecisionEventDto> history(final String ref, final String sha, final String subject,
            final String changePath, final Long pullRequest, final Long sourceRepository) {
        final OpenSpecSnapshotDto snapshot = reviews.snapshot(ref, sha, subject, pullRequest, sourceRepository);
        final Project project = access.requireAccess(ref, subject);
        // SP-RV-0008: only active or PR changes in this snapshot have a trail; archived and unknown changes are not disclosed.
        final List<ChangeReviewSummaryDto> summaries = reviews.summaries(project, snapshot, pullRequest);
        final ChangeReviewSummaryDto change = summaries.stream()
                .filter(item -> item.getChangePath().equals(changePath)).findFirst().orElseThrow(ProjectNotFoundException::new);
        final Set<List<String>> current = change.getRequirements().stream()
                .map(item -> List.of(item.getPath(), item.getRequirement(), item.getContentHash())).collect(Collectors.toSet());
        final String activePath = ReviewSummaries.activePath(changePath);
        final boolean moved = pullRequest != null && !activePath.equals(changePath) && summaries.stream()
                .filter(item -> activePath.equals(ReviewSummaries.activePath(item.getChangePath()))).count() == 1;
        final List<RequirementDecision> events = reviews.decisions(project, snapshot.getRepositoryId(), pullRequest).stream()
                .filter(item -> item.getPath().startsWith(changePath + "/") || (moved && item.getPath().startsWith(activePath + "/"))).toList();
        final ContentVersions versions = reviews.versions(project, snapshot, pullRequest, summaries);
        final Function<String, DecisionActorDto> names = actors.resolver();
        final Map<List<String>, String> previous = new HashMap<>();
        final List<DecisionEventDto> trail = new ArrayList<>();
        // Walk oldest first so each event knows the outcome it replaced, across content edits of the same heading.
        for (final RequirementDecision event : events.reversed()) {
            final String path = moved && event.getPath().startsWith(activePath + "/")
                    ? changePath + event.getPath().substring(activePath.length()) : event.getPath();
            final List<String> heading = List.of(path, event.getRequirement());
            final String before = previous.put(heading, event.getDecision());
            trail.addFirst(new DecisionEventDto().path(path).requirement(event.getRequirement())
                    .decision(DecisionEventDto.DecisionEnum.fromValue(event.getDecision())).reason(event.getReason())
                    .previousDecision(before == null ? null : DecisionEventDto.PreviousDecisionEnum.fromValue(before))
                    .decidedBy(names.apply(event.getDecidedBy())).decidedAt(event.getCreatedAt())
                    .importSource(event.getImportSource()).externalDecidedAt(event.getExternalDecidedAt())
                    .carriedForward(event.getCarriedFromHash() == null ? null : true)
                    .contentVersion(versions.of(event.getPath(), event.getRequirement(), event.getContentHash()))
                    .current(current.contains(List.of(path, event.getRequirement(), event.getContentHash()))));
        }
        return trail;
    }

    /** One requirement's content versions with their text when saved and the changes that produced them (SP-RV-0036, SP-RV-0044). */
    public List<RequirementVersionDto> versions(final String ref, final String sha, final String subject, final String path, final String requirement,
            final Long pullRequest, final Long sourceRepository) {
        final OpenSpecSnapshotDto snapshot = reviews.snapshot(ref, sha, subject, pullRequest, sourceRepository);
        final Project project = access.requireAccess(ref, subject);
        final List<ChangeReviewSummaryDto> summaries = reviews.summaries(project, snapshot, pullRequest);
        final ContentVersions versions = reviews.versions(project, snapshot, pullRequest, summaries);
        final List<String> hashes = versions.hashes(path, requirement);
        // SP-RV-0036: a heading neither in the snapshot nor with events is not disclosed.
        if (hashes.isEmpty()) {
            throw new ProjectNotFoundException();
        }
        final Map<String, String> texts = new HashMap<>();
        snapshot.getFiles().stream().filter(file -> file.getPath().equals(path)).forEach(file -> collect(file, requirement, texts));
        for (final ChangeRequestThread thread : reviews.threads(project, snapshot.getRepositoryId(), pullRequest)) {
            if (thread.getPath().equals(path) && thread.getRequirement().equals(requirement) && thread.getRequestedText() != null && !thread.getRequestedText().isBlank()) {
                texts.putIfAbsent(thread.getContentHash(), thread.getRequestedText());
            }
        }
        // SP-RV-0049: archived changes' deltas and stored prior specs of the same spec.
        if (pullRequest == null && ReviewSummaries.baseline(path) && !texts.keySet().containsAll(hashes)) {
            final String capabilitySpec = path.substring(path.indexOf("specs/"));
            snapshot.getFiles().stream().filter(file -> file.getPath().startsWith("changes/archive/") && file.getPath().endsWith("/" + capabilitySpec))
                    .forEach(file -> RequirementAnchors.parse(file).stream().filter(anchor -> anchor.requirement().equals(requirement))
                            .forEach(anchor -> texts.putIfAbsent(anchor.contentHash(), anchor.content())));
            snapshots.priorSpecsForSnapshot(project, snapshot.getSourceCommitSha()).values().stream().flatMap(List::stream)
                    .filter(prior -> prior.getPath().equals(path) && prior.getContent() != null)
                    .forEach(prior -> collect(new OpenSpecSnapshotFileDto().path(path).content(prior.getContent()), requirement, texts));
        }
        // Older saved snapshots only when a version still lacks text; newest first and stop once all are found. PR sources keep no saved history (SP-RV-0044).
        if (pullRequest == null && !texts.keySet().containsAll(hashes)) {
            for (final OpenSpecSnapshotFileDto file : snapshots.savedFiles(project, snapshot.getRepositoryId(), path)) {
                collect(file, requirement, texts);
                if (texts.keySet().containsAll(hashes)) {
                    break;
                }
            }
        }
        final String current = summaries.stream().flatMap(summary -> summary.getRequirements().stream())
                .filter(item -> item.getPath().equals(path) && item.getRequirement().equals(requirement))
                .map(item -> item.getContentHash()).findFirst().orElse(null);
        final List<ChangeText> changes = changes(snapshot, path, requirement);
        // SP-RV-0047: the first-parent merge that introduced each baseline text names its changes; text matching (SP-RV-0036) is the fallback.
        final SpecFileHistory.Mainline mainline = pullRequest == null && ReviewSummaries.baseline(path)
                ? specHistory.mainline(project, snapshot.getRepositoryId(), snapshot.getSourceCommitSha(), path) : new SpecFileHistory.Mainline(List.of(), false);
        return hashes.reversed().stream().map(hash -> {
            final String text = texts.get(hash);
            final RequirementVersionDto version = new RequirementVersionDto().contentVersion(versions.of(path, requirement, hash))
                    .current(hash.equals(current)).firstRecordedAt(versions.firstRecordedAt(path, requirement, hash)).text(text);
            final Introduced introduced = introduced(mainline, path, requirement, hash, text);
            if (introduced == null) {
                return version.changes(producing(changes, hash, text));
            }
            final SpecFileHistory.Step step = introduced.step();
            final List<ChangeText> merged = changes.stream().filter(item -> step.changes().stream()
                    .anyMatch(folder -> baseName(folder).equals(baseName(item.change().getPath())))).toList();
            final List<RequirementVersionChangeDto> exact = producing(merged, hash, text);
            return version.commit(new RequirementVersionCommitDto().sha(step.sha()).committedAt(step.committedAt()).pullRequest(step.pullRequest())
                    .initial(introduced.initial() ? true : null))
                    .changes(exact.isEmpty() ? merged.stream().map(ChangeText::change).toList() : exact);
        }).toList();
    }

    /** {@code changes/archive/2026-10-09-x} and {@code changes/x} name the same change. */
    private static String baseName(final String folder) {
        return folder.substring(folder.lastIndexOf('/') + 1).replaceFirst("^\\d{4}-\\d{2}-\\d{2}-", "");
    }

    private record Introduced(SpecFileHistory.Step step, boolean initial) { }

    /**
     * Oldest step of the newest run of steps whose file has this text, by words when the text is known so a reflow does
     * not start a run, else by hash; {@code initial} when no older step has the requirement. Null when the history is not
     * read or the run reaches the end of a truncated history.
     */
    private static Introduced introduced(final SpecFileHistory.Mainline mainline, final String path, final String requirement,
            final String hash, final String text) {
        final List<SpecFileHistory.Step> steps = mainline.steps();
        final List<List<RequirementAnchors.Anchor>> anchors = steps.stream().map(step -> RequirementAnchors.parseBaseline(
                new OpenSpecSnapshotFileDto().path(path).content(step.content())).stream().filter(anchor -> anchor.requirement().equals(requirement)).toList()).toList();
        final String words = text == null ? null : RequirementAnchors.words(text);
        final Predicate<RequirementAnchors.Anchor> same = words == null ? anchor -> anchor.contentHash().equals(hash)
                : anchor -> RequirementAnchors.words(anchor.content()).equals(words);
        int first = -1;
        for (int index = 0; index < steps.size(); index++) {
            if (anchors.get(index).stream().anyMatch(same)) {
                first = index;
            } else if (first >= 0) {
                break;
            }
        }
        if (first < 0 || first == steps.size() - 1 && !mainline.complete()) {
            return null;
        }
        return new Introduced(steps.get(first), first == steps.size() - 1 || anchors.get(first + 1).isEmpty());
    }

    private record ChangeText(String hash, String words, RequirementVersionChangeDto change) { }

    /** SP-RV-0036: same text by hash, or by words when the version's text is known, so a delta wrapped differently from the synced spec still counts. */
    private static List<RequirementVersionChangeDto> producing(final List<ChangeText> changes, final String hash, final String text) {
        final String words = text == null ? null : RequirementAnchors.words(text);
        return changes.stream().filter(item -> item.hash().equals(hash) || item.words().equals(words)).map(ChangeText::change).toList();
    }

    /** ADDED or MODIFIED delta sections of this requirement in the capability's change files; applied newest first, then proposed by name. */
    private static List<ChangeText> changes(final OpenSpecSnapshotDto snapshot, final String path, final String requirement) {
        final int specs = path.lastIndexOf("specs/");
        final String capabilitySpec = specs < 0 ? path : path.substring(specs);
        final List<ChangeText> found = new ArrayList<>();
        snapshot.getFiles().stream().filter(file -> file.getPath().startsWith("changes/") && file.getPath().endsWith("/" + capabilitySpec))
                .forEach(file -> RequirementAnchors.parse(file).stream()
                        .filter(anchor -> anchor.requirement().equals(requirement) && ("ADDED".equals(anchor.operation()) || "MODIFIED".equals(anchor.operation())))
                        .forEach(anchor -> {
                            final String change = file.getPath().substring(0, file.getPath().length() - capabilitySpec.length() - 1);
                            found.add(new ChangeText(anchor.contentHash(), RequirementAnchors.words(anchor.content()), new RequirementVersionChangeDto().path(change)
                                    .name(change.substring(change.lastIndexOf('/') + 1)).applied(change.startsWith("changes/archive/"))
                                    .operation(RequirementVersionChangeDto.OperationEnum.fromValue(anchor.operation()))));
                        }));
        final Comparator<RequirementVersionChangeDto> order = Comparator.comparing(RequirementVersionChangeDto::getApplied).reversed()
                .thenComparing((a, b) -> a.getApplied() ? b.getPath().compareTo(a.getPath()) : a.getName().compareTo(b.getName()));
        found.sort(Comparator.comparing(ChangeText::change, order));
        return found;
    }

    private static void collect(final OpenSpecSnapshotFileDto file, final String requirement, final Map<String, String> texts) {
        (ReviewSummaries.baseline(file.getPath()) ? RequirementAnchors.parseBaseline(file) : RequirementAnchors.parse(file)).stream()
                .filter(anchor -> anchor.requirement().equals(requirement)).forEach(anchor -> texts.putIfAbsent(anchor.contentHash(), anchor.content()));
    }

    /** Previews a decision import without writing anything (SP-RV-0017). */
    public DecisionImportResultDto previewImport(final String ref, final String sha, final String subject, final DecisionImportRequest request,
            final Long pullRequest, final Long sourceRepository) {
        final OpenSpecSnapshotDto snapshot = reviews.snapshot(ref, sha, subject, pullRequest, sourceRepository);
        final Project project = access.requireAccess(ref, subject);
        final Map<String, String> mapping = mapping(request);
        final List<DecisionImportClassifier.Row> rows = classifier.classify(project, snapshot, pullRequest, request.getSource(), request.getRecords(), mapping,
                Boolean.TRUE.equals(request.getCarryForward()));
        return result(rows, mapping, Set.of());
    }

    /** Saved mappings of the source, overlaid with the ones in the request. */
    Map<String, String> mapping(final DecisionImportRequest request) {
        final Map<String, String> mapping = new LinkedHashMap<>();
        for (final ExternalReviewer reviewer : reviewers.findAllBySourceAndDeletedAtAfter(request.getSource(), Instant.now())) {
            mapping.put(reviewer.getName(), reviewer.getAccountSubject());
        }
        if (request.getReviewers() != null) {
            for (final DecisionImportReviewer reviewer : request.getReviewers()) {
                mapping.put(reviewer.getName().strip(), reviewer.getAccountId());
            }
        }
        return mapping;
    }

    DecisionImportResultDto result(final List<DecisionImportClassifier.Row> rows, final Map<String, String> mapping,
            final Set<String> imported) {
        final List<DecisionImportRecordResultDto> records = new ArrayList<>();
        for (final DecisionImportClassifier.Row row : rows) {
            final DecisionImportRecordResultDto record = new DecisionImportRecordResultDto()
                    .requirementId(row.record().getRequirementId() == null ? "" : row.record().getRequirementId())
                    .classification(imported.contains(row.key()) ? DecisionImportRecordResultDto.ClassificationEnum.IMPORTED : row.classification())
                    .names(row.names()).matchedBy(row.matchedBy()).carriedForward(row.carriedFrom() != null);
            if (row.target() != null) {
                record.changePath(row.target().changePath()).requirement(row.target().anchor().getRequirement());
            }
            if (row.outcome() != null) {
                record.decision(row.outcome().decision());
            }
            records.add(record);
        }
        final Map<String, String> names = new HashMap<>();
        final List<DecisionImportReviewerDto> people = DecisionImportClassifier.names(rows).stream().map(name -> {
            final String accountId = mapping.get(name);
            final DecisionImportReviewerDto person = new DecisionImportReviewerDto().name(name).accountId(accountId);
            if (accountId != null) {
                person.displayName(names.computeIfAbsent(accountId, id -> accounts.displayName(id).orElse(null)));
            }
            return person;
        }).toList();
        return new DecisionImportResultDto().records(records).reviewers(people);
    }
}
