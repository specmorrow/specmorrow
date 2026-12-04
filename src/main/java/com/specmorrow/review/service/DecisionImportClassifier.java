package com.specmorrow.review.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import com.specmorrow.dto.ChangeReviewSummaryDto;
import com.specmorrow.dto.DecisionImportFollowUp;
import com.specmorrow.dto.DecisionImportRecord;
import com.specmorrow.dto.DecisionImportRecordResultDto.ClassificationEnum;
import com.specmorrow.dto.DecisionImportRecordResultDto.DecisionEnum;
import com.specmorrow.dto.DecisionImportRecordResultDto.MatchedByEnum;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.dto.RequirementReviewDto;
import com.specmorrow.openspec.service.SpecFileHistory;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.RequirementDecision;
import com.specmorrow.review.repository.RequirementDecisionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Classifies external review records against one snapshot; see openspec/specs/review/spec.md (SP-RV-0018, SP-RV-0019). */
@Component
@RequiredArgsConstructor
class DecisionImportClassifier {
    static final int TEXT_LENGTH = 20000;
    /** Import-key suffix of a copy carried forward from an earlier import (SP-RV-0034). */
    static final String CARRIED = "|carried";
    private static final Pattern REQUIREMENT_ID = Pattern.compile("^`?([A-Z][A-Z0-9]*(?:-[A-Z0-9]+)*-\\d+)`?(?:\\s|$)");
    private final ReviewSummaries reviews;
    private final ProjectAccessService access;
    private final RequirementDecisionRepository decisions;
    private final SpecFileHistory specHistory;

    record Target(String changePath, RequirementReviewDto anchor, String content) { }

    /** A record's effective outcome: who decided what, when, and the optional author response. */
    record Outcome(DecisionEnum decision, String actor, Instant decidedAt, String reason, String contentHash,
            String responder, String response) {
        List<String> names() {
            return responder == null ? List.of(actor) : List.of(actor, responder);
        }
    }

    /**
     * {@code carriedFrom} is the reviewed text when the record is carried forward to {@code target}, the current text (SP-RV-0032).
     * {@code imported} is the stored decision of an ALREADY_IMPORTED record, or its carried copy when there is one (SP-RV-0034).
     */
    record Row(DecisionImportRecord record, ClassificationEnum classification, Target target, Outcome outcome, List<String> names,
            MatchedByEnum matchedBy, Target carriedFrom, RequirementDecision imported) {
        String key() {
            return DecisionImportClassifier.key(record);
        }
    }

    /** Earlier baseline text: by path, requirement ID and external hash, and per path each version's targets by ID, newest first. */
    private record History(Map<List<String>, Target> byHash, Map<String, List<Dated>> byFile) {
        /** SP-RV-0028: the requirement in the newest version committed at or before {@code at}; null when there is none. */
        Target at(final String path, final String id, final Instant at) {
            for (final Dated version : byFile.getOrDefault(path, List.of())) {
                if (!version.committedAt().isAfter(at)) {
                    return version.targets().get(id);
                }
            }
            return null;
        }
    }

    private record Dated(Instant committedAt, Map<String, Target> targets) { }

    List<Row> classify(final Project project, final OpenSpecSnapshotDto snapshot, final Long pullRequest, final String source,
            final List<DecisionImportRecord> records, final Map<String, String> mapping, final boolean carryForward) {
        final Map<String, List<Target>> targets = targets(project, snapshot, pullRequest);
        final List<RequirementDecision> history = decisions
                .findAllByProjectAndRepositoryIdAndDeletedAtAfterOrderByIdDesc(project, snapshot.getRepositoryId(), Instant.now()).stream()
                .filter(item -> Objects.equals(item.getPullRequest(), pullRequest)).toList();
        final History earlier = earlier(project, snapshot, records, targets);
        final Map<String, Boolean> members = new HashMap<>();
        final Set<String> keys = new HashSet<>();
        final List<Row> rows = new ArrayList<>();
        for (final DecisionImportRecord record : records) {
            rows.add(classify(project, record, targets, earlier, history, source, mapping, members, keys));
        }
        return carryForward ? carryForward(rows, targets, history) : rows;
    }

    /**
     * SP-RV-0032 and SP-RV-0034 (ADR sp-033): per requirement ID, the record with the latest original time among MATCHED,
     * HISTORICAL and stored ALREADY_IMPORTED ones, ties going to the later record, moves to the current text when it is on
     * earlier text and not carried yet. Other rows keep their classification.
     */
    static List<Row> carryForward(final List<Row> rows, final Map<String, List<Target>> targets, final List<RequirementDecision> history) {
        final Map<String, Integer> newest = new HashMap<>();
        for (int index = 0; index < rows.size(); index++) {
            final Row row = rows.get(index);
            if (row.classification() == ClassificationEnum.MATCHED || row.classification() == ClassificationEnum.HISTORICAL || row.imported() != null) {
                final Integer best = newest.get(row.record().getRequirementId());
                if (best == null || !row.outcome().decidedAt().isBefore(rows.get(best).outcome().decidedAt())) {
                    newest.put(row.record().getRequirementId(), index);
                }
            }
        }
        final List<Row> result = new ArrayList<>(rows);
        for (final int index : newest.values()) {
            final Row row = rows.get(index);
            if (row.classification() == ClassificationEnum.HISTORICAL) {
                final Target current = targets.get(row.record().getRequirementId()).getFirst();
                result.set(index, decided(history, current, row.outcome())
                        ? row(row.record(), ClassificationEnum.ALREADY_DECIDED, current, row.outcome(), List.of())
                        : new Row(row.record(), ClassificationEnum.HISTORICAL, current, row.outcome(), List.of(), row.matchedBy(), row.target(), null));
            } else if (row.imported() != null && row.imported().getCarriedFromHash() == null
                    && !row.imported().getContentHash().equals(row.target().anchor().getContentHash())
                    && !decided(history, row.target(), row.outcome())) {
                final Target reviewed = new Target(row.target().changePath(), new RequirementReviewDto().path(row.imported().getPath())
                        .requirement(row.imported().getRequirement()).contentHash(row.imported().getContentHash()), null);
                result.set(index, new Row(row.record(), ClassificationEnum.ALREADY_IMPORTED, row.target(), row.outcome(), List.of(), null, reviewed, row.imported()));
            }
        }
        return result;
    }

    /** SP-RV-0019: a decision made in Specmorrow, or an import with an equal or later original time, on the target's text wins. */
    private static boolean decided(final List<RequirementDecision> history, final Target target, final Outcome outcome) {
        return history.stream().anyMatch(event -> event.getPath().equals(target.anchor().getPath())
                && event.getRequirement().equals(target.anchor().getRequirement())
                && event.getContentHash().equals(target.anchor().getContentHash())
                && (event.getImportSource() == null || !event.getExternalDecidedAt().isBefore(outcome.decidedAt())));
    }

    /**
     * SP-RV-0027 and SP-RV-0028: earlier versions of baseline requirements whose current text does not match a record.
     * History is read once per file, within the reader's limits.
     */
    private History earlier(final Project project, final OpenSpecSnapshotDto snapshot,
            final List<DecisionImportRecord> records, final Map<String, List<Target>> targets) {
        final Set<String> paths = new LinkedHashSet<>();
        for (final DecisionImportRecord record : records) {
            final List<Target> matches = targets.getOrDefault(record.getRequirementId(), List.of());
            final Outcome outcome = record.getStatus() == null ? null : outcome(record);
            if (matches.size() == 1 && ReviewSummaries.baseline(matches.getFirst().changePath()) && outcome != null
                    && !artifactHash(matches.getFirst().content()).equals(outcome.contentHash())) {
                paths.add(matches.getFirst().anchor().getPath());
            }
        }
        final History earlier = new History(new HashMap<>(), new HashMap<>());
        specHistory.versions(project, snapshot.getRepositoryId(), snapshot.getSourceCommitSha(), paths)
                .forEach((path, versions) -> versions.forEach(version -> index(earlier, path, version)));
        return earlier;
    }

    private static void index(final History earlier, final String path, final SpecFileHistory.Version version) {
        final Map<String, Target> byId = new HashMap<>();
        for (final RequirementAnchors.Anchor anchor : RequirementAnchors.parseBaseline(new OpenSpecSnapshotFileDto().path(path).content(version.content()))) {
            final Matcher id = REQUIREMENT_ID.matcher(anchor.requirement());
            if (id.find()) {
                final Target target = new Target("specs/" + capability(path),
                        new RequirementReviewDto().path(path).requirement(anchor.requirement()).contentHash(anchor.contentHash()), anchor.content());
                earlier.byHash().putIfAbsent(List.of(path, id.group(1), artifactHash(anchor.content())), target);
                byId.putIfAbsent(id.group(1), target);
            }
        }
        earlier.byFile().computeIfAbsent(path, ignored -> new ArrayList<>()).add(new Dated(version.committedAt(), byId));
    }

    private static String capability(final String path) {
        return path.substring("specs/".length(), path.length() - "/spec.md".length());
    }

    private Row classify(final Project project, final DecisionImportRecord record, final Map<String, List<Target>> targets,
            final History earlier, final List<RequirementDecision> history, final String source, final Map<String, String> mapping,
            final Map<String, Boolean> members, final Set<String> keys) {
        if (record.getStatus() == null || "decision_pending".equals(record.getStatus())) {
            return row(record, ClassificationEnum.SKIPPED_NO_DECISION, null, null, List.of());
        }
        final Outcome outcome = outcome(record);
        if (outcome == null) {
            return row(record, ClassificationEnum.INVALID, null, null, List.of());
        }
        final List<Target> matches = targets.getOrDefault(record.getRequirementId(), List.of());
        if (matches.isEmpty()) {
            return row(record, ClassificationEnum.NO_ACTIVE_CHANGE, null, outcome, List.of());
        }
        if (matches.size() > 1) {
            return row(record, ClassificationEnum.AMBIGUOUS_CHANGE, null, outcome, List.of());
        }
        final Target current = matches.getFirst();
        final List<String> unmapped = outcome.names().stream().filter(name -> !mapping.containsKey(name)).distinct().toList();
        if (!unmapped.isEmpty()) {
            return row(record, ClassificationEnum.UNMAPPED_REVIEWER, current, outcome, unmapped);
        }
        final List<String> outsiders = outcome.names().stream().distinct()
                .filter(name -> !members.computeIfAbsent(mapping.get(name), subject -> access.isMember(project, subject))).toList();
        if (!outsiders.isEmpty()) {
            return row(record, ClassificationEnum.NOT_A_MEMBER, current, outcome, outsiders);
        }
        final String key = key(record);
        if (!keys.add(key)) {
            return row(record, ClassificationEnum.ALREADY_IMPORTED, current, outcome, List.of());
        }
        final RequirementDecision stored = decisions.findByProjectAndImportSourceAndImportKey(project, source, key + CARRIED)
                .or(() -> decisions.findByProjectAndImportSourceAndImportKey(project, source, key)).orElse(null);
        if (stored != null) {
            return new Row(record, ClassificationEnum.ALREADY_IMPORTED, current, outcome, List.of(), null, null, stored);
        }
        final Target historical = outcome.contentHash() == null ? null
                : earlier.byHash().get(List.of(current.anchor().getPath(), record.getRequirementId(), outcome.contentHash()));
        // SP-RV-0028: with no version matching the hash, the text committed when the decision was made.
        final Target dated = historical != null || !ReviewSummaries.baseline(current.changePath()) ? null
                : earlier.at(current.anchor().getPath(), record.getRequirementId(), outcome.decidedAt());
        final ClassificationEnum verdict;
        Target target = current;
        MatchedByEnum matchedBy = MatchedByEnum.CONTENT_HASH;
        if (artifactHash(current.content()).equals(outcome.contentHash())) {
            verdict = ClassificationEnum.MATCHED;
        } else if (historical != null) {
            verdict = ClassificationEnum.HISTORICAL;
            target = historical;
        } else if (dated != null) {
            matchedBy = MatchedByEnum.REVIEW_DATE;
            final boolean unchanged = dated.anchor().getContentHash().equals(current.anchor().getContentHash());
            verdict = unchanged ? ClassificationEnum.MATCHED : ClassificationEnum.HISTORICAL;
            target = unchanged ? current : dated;
        } else {
            verdict = ClassificationEnum.CONTENT_UNVERIFIED;
            matchedBy = null;
        }
        if (decided(history, target, outcome)) {
            return row(record, ClassificationEnum.ALREADY_DECIDED, target, outcome, List.of());
        }
        return new Row(record, verdict, target, outcome, List.of(), matchedBy, null, null);
    }

    /** SP-RV-0018 and SP-RV-0021; null when the record is invalid. */
    static Outcome outcome(final DecisionImportRecord record) {
        if (blank(record.getRequirementId()) || blank(record.getReviewedBy()) || record.getReviewedAt() == null) {
            return null;
        }
        final String note = trimmed(record.getNote());
        final DecisionImportFollowUp resolution = record.getResolution();
        final DecisionImportFollowUp response = record.getResponse();
        final Outcome outcome = switch (record.getStatus()) {
            case "approved" -> resolution != null && !blank(resolution.getResolvedBy())
                    ? new Outcome(DecisionEnum.APPROVED, resolution.getResolvedBy().strip(),
                            resolution.getResolvedAt() == null ? record.getReviewedAt() : resolution.getResolvedAt(),
                            trimmed(resolution.getNote()),
                            resolution.getContentHash() == null ? record.getContentHash() : resolution.getContentHash(), null, null)
                    : new Outcome(DecisionEnum.APPROVED, record.getReviewedBy().strip(), record.getReviewedAt(), note,
                            record.getContentHash(), null, null);
            case "rejected" -> new Outcome(DecisionEnum.REJECTED, record.getReviewedBy().strip(), record.getReviewedAt(), note,
                    record.getContentHash(), null, null);
            // SP-RV-0021: a resolution on a request that was raised again does not resolve it.
            case "change_requested" -> response != null && !blank(response.getRespondedBy()) && !blank(response.getNote())
                    ? new Outcome(DecisionEnum.CHANGES_REQUESTED, record.getReviewedBy().strip(), record.getReviewedAt(), note,
                            record.getContentHash(), response.getRespondedBy().strip(), response.getNote().strip())
                    : new Outcome(DecisionEnum.CHANGES_REQUESTED, record.getReviewedBy().strip(), record.getReviewedAt(), note,
                            record.getContentHash(), null, null);
            default -> null;
        };
        if (outcome == null || tooLong(outcome.reason()) || tooLong(outcome.response())
                || outcome.decision() != DecisionEnum.APPROVED && outcome.reason() == null) {
            return null;
        }
        return outcome;
    }

    private Map<String, List<Target>> targets(final Project project, final OpenSpecSnapshotDto snapshot, final Long pullRequest) {
        final Map<List<String>, String> contents = new HashMap<>();
        for (final OpenSpecSnapshotFileDto file : snapshot.getFiles()) {
            if (file.getPath().startsWith("changes/") && file.getPath().endsWith("/spec.md")) {
                RequirementAnchors.parse(file).forEach(anchor -> contents.put(List.of(anchor.path(), anchor.requirement()), anchor.content()));
            } else if (file.getPath().startsWith("specs/") && file.getPath().endsWith("/spec.md")) {
                RequirementAnchors.parseBaseline(file).forEach(anchor -> contents.put(List.of(anchor.path(), anchor.requirement()), anchor.content()));
            }
        }
        final Map<String, List<Target>> changes = new HashMap<>();
        final Map<String, List<Target>> baseline = new HashMap<>();
        for (final ChangeReviewSummaryDto change : reviews.summaries(project, snapshot, pullRequest)) {
            final Map<String, List<Target>> into = ReviewSummaries.baseline(change.getChangePath()) ? baseline : changes;
            for (final RequirementReviewDto anchor : change.getRequirements()) {
                final Matcher id = REQUIREMENT_ID.matcher(anchor.getRequirement());
                if (id.find()) {
                    into.computeIfAbsent(id.group(1), ignored -> new ArrayList<>())
                            .add(new Target(change.getChangePath(), anchor, contents.get(List.of(anchor.getPath(), anchor.getRequirement()))));
                }
            }
        }
        // SP-RV-0027: a requirement under review in an active change is matched there, not in the baseline.
        baseline.forEach(changes::putIfAbsent);
        return changes;
    }

    /** The external review tool's hash: SHA-256 of the section without its heading line, trimmed, first 12 hex characters. */
    static String artifactHash(final String content) {
        final int heading = content.indexOf('\n');
        final String body = heading < 0 ? "" : content.substring(heading + 1).strip();
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(body.getBytes(StandardCharsets.UTF_8))).substring(0, 12);
        } catch (final NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 not available", exception);
        }
    }

    /** Every distinct name an importable record depends on, in record order. */
    static List<String> names(final List<Row> rows) {
        final Set<String> names = new LinkedHashSet<>();
        rows.stream().filter(row -> row.outcome() != null).forEach(row -> names.addAll(row.outcome().names()));
        return List.copyOf(names);
    }

    private static String key(final DecisionImportRecord record) {
        return record.getRequirementId() + "|" + record.getReviewedAt();
    }

    private static Row row(final DecisionImportRecord record, final ClassificationEnum classification, final Target target,
            final Outcome outcome, final List<String> names) {
        return new Row(record, classification, target, outcome, names, null, null, null);
    }

    private static boolean blank(final String value) {
        return value == null || value.isBlank();
    }

    private static String trimmed(final String value) {
        return blank(value) ? null : value.strip();
    }

    private static boolean tooLong(final String value) {
        return value != null && value.length() > TEXT_LENGTH;
    }
}
