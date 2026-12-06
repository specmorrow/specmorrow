package com.specmorrow.openspec.service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.specmorrow.dto.ChangePullRequestCollectionDto;
import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.openspec.entity.SpecRequirementRef;
import com.specmorrow.openspec.exception.InvalidKnowledgeRequestException;
import com.specmorrow.openspec.repository.SpecRequirementRefRepository;
import com.specmorrow.openspec.repository.SpecRequirementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Deterministic structural conflict checks of a proposed change against the baseline index (SP-K-0010, design D7). */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ConflictCheckService {
    public static final int MAX_DRAFT_BYTES = 256 * 1024;

    private final SpecKnowledgeQueryService knowledge;
    private final SpecRequirementRepository requirements;
    private final SpecRequirementRefRepository references;
    private final PullRequestQueryService pullRequests;

    /** Declaration order is the output order. The first four and the dangling reference stop a proposal. */
    public enum Kind {
        UNKNOWN_TARGET(true),
        ALREADY_EXISTS(true),
        DUPLICATE_ID(true),
        CONCURRENT_CHANGE(false),
        DANGLING_REFERENCE(true),
        UNADDRESSED_DEPENDENT(false);

        private final boolean blocking;

        Kind(final boolean blocking) {
            this.blocking = blocking;
        }

        public boolean blocking() {
            return blocking;
        }
    }

    /** A draft delta spec: the capability path (e.g. {@code mem/policy}) and its delta markdown. */
    public record Draft(String capability, String content) { }

    /** Names the requirement, and for a concurrent change the other pull request. */
    public record Finding(Kind kind, String capability, String requirement, String evidence, Long pullRequest,
            String pullRequestTitle) { }

    public record Result(String baselineCommit, List<Finding> findings) {
        public boolean blocked() {
            return findings.stream().anyMatch(finding -> finding.kind().blocking());
        }
    }

    /** Checks the delta specs of an open pull request. */
    public Result checkPullRequest(final String ref, final String subject, final long number) {
        final ChangePullRequestCollectionDto collection = pullRequests.list(ref, subject, false);
        final ChangePullRequestDto target = open(collection).stream()
                .filter(pr -> pr.getNumber() == number)
                .findFirst()
                .orElseThrow(() -> new InvalidKnowledgeRequestException("pull request " + number + " is not an open change"));
        return check(ref, subject, operations(target), collection, number);
    }

    /** Checks draft delta text that is not in a pull request yet. */
    public Result checkDraft(final String ref, final String subject, final List<Draft> drafts) {
        if (drafts == null || drafts.isEmpty()) {
            throw new InvalidKnowledgeRequestException("give at least one draft delta spec");
        }
        final int bytes = drafts.stream().mapToInt(draft -> draft.content().getBytes(StandardCharsets.UTF_8).length).sum();
        if (bytes > MAX_DRAFT_BYTES) {
            throw new InvalidKnowledgeRequestException("the draft is larger than " + MAX_DRAFT_BYTES / 1024 + " KB");
        }
        final List<Operation> operations = new ArrayList<>();
        for (final Draft draft : drafts) {
            if (draft.capability() == null || draft.capability().isBlank()) {
                throw new InvalidKnowledgeRequestException("each draft needs a capability");
            }
            DeltaParser.parse("specs/" + draft.capability().strip() + "/spec.md", draft.content())
                    .forEach(operation -> operations.add(new Operation(operation, draft.content())));
        }
        return check(ref, subject, operations, pullRequests.list(ref, subject, false), null);
    }

    /** An operation with the delta text it came from, to find the IDs its text mentions. */
    private record Operation(DeltaParser.Operation delta, String source) { }

    private Result check(final String ref, final String subject, final List<Operation> operations,
            final ChangePullRequestCollectionDto collection, final Long ownNumber) {
        final SpecKnowledgeQueryService.Baseline baseline = knowledge.baseline(ref, subject);
        final List<SpecRequirementRepository.KeyRow> rows = requirements.findKeysBySnapshotId(baseline.snapshotId());
        final Map<String, Set<String>> keysByCapability = new HashMap<>();
        final Map<String, Set<String>> capabilitiesById = new HashMap<>();
        for (final SpecRequirementRepository.KeyRow row : rows) {
            keysByCapability.computeIfAbsent(row.getCapabilityPath(), key -> new HashSet<>()).add(row.getRequirementKey());
            if (row.getRequirementId() != null) {
                capabilitiesById.computeIfAbsent(row.getRequirementId(), key -> new HashSet<>()).add(row.getCapabilityPath());
            }
        }
        final List<Finding> findings = new ArrayList<>();
        final Set<String> touched = new HashSet<>();
        final Map<String, Integer> addedIds = new HashMap<>();
        final Set<String> definedByDelta = new HashSet<>();
        for (final Operation operation : operations) {
            final DeltaParser.Operation delta = operation.delta();
            touched.add(delta.capability() + "\n" + delta.key());
            if (delta.newKey() != null) {
                touched.add(delta.capability() + "\n" + delta.newKey());
                if (delta.newId() != null) {
                    definedByDelta.add(delta.newId());
                }
            }
            if (delta.type() == DeltaParser.Type.ADDED && delta.id() != null) {
                addedIds.merge(delta.id(), 1, Integer::sum);
                definedByDelta.add(delta.id());
            }
        }

        final Set<String> reported = new HashSet<>();
        for (final Operation operation : operations) {
            final DeltaParser.Operation delta = operation.delta();
            final Set<String> inCapability = keysByCapability.getOrDefault(delta.capability(), Set.of());
            final String name = delta.id() != null ? delta.id() : delta.title();
            switch (delta.type()) {
                case MODIFIED, REMOVED, RENAMED -> {
                    if (!inCapability.contains(delta.key())) {
                        findings.add(new Finding(Kind.UNKNOWN_TARGET, delta.capability(), name,
                                delta.type() + " targets a requirement the baseline does not define in this capability", null, null));
                    }
                }
                case ADDED -> {
                    if (inCapability.contains(delta.key())) {
                        findings.add(new Finding(Kind.ALREADY_EXISTS, delta.capability(), name,
                                "ADDED requirement already exists in this capability of the baseline", null, null));
                    }
                    if (delta.id() != null) {
                        final Set<String> elsewhere = new LinkedHashSet<>(capabilitiesById.getOrDefault(delta.id(), Set.of()));
                        elsewhere.remove(delta.capability());
                        if (!elsewhere.isEmpty()) {
                            findings.add(new Finding(Kind.DUPLICATE_ID, delta.capability(), delta.id(),
                                    "ID is already defined in " + String.join(", ", new java.util.TreeSet<>(elsewhere)), null, null));
                        } else if (addedIds.get(delta.id()) > 1 && reported.add(delta.id())) {
                            findings.add(new Finding(Kind.DUPLICATE_ID, delta.capability(), delta.id(),
                                    "ID is added more than once in this change", null, null));
                        }
                    }
                }
                default -> { }
            }
        }

        // Another open change touching the same capability and requirement.
        for (final ChangePullRequestDto other : open(collection)) {
            if (ownNumber != null && other.getNumber().equals(ownNumber)) {
                continue;
            }
            final Set<String> seen = new HashSet<>();
            for (final Operation theirs : operations(other)) {
                final DeltaParser.Operation delta = theirs.delta();
                for (final String key : keys(delta)) {
                    final String slot = delta.capability() + "\n" + key;
                    if (touched.contains(slot) && seen.add(slot)) {
                        findings.add(new Finding(Kind.CONCURRENT_CHANGE, delta.capability(),
                                delta.id() != null ? delta.id() : delta.title(),
                                "Also " + delta.type() + " by open pull request #" + other.getNumber(),
                                other.getNumber(), other.getTitle()));
                    }
                }
            }
        }

        // Mentions of IDs that nothing defines.
        for (final Operation operation : operations) {
            final DeltaParser.Operation delta = operation.delta();
            if (delta.type() != DeltaParser.Type.ADDED && delta.type() != DeltaParser.Type.MODIFIED) {
                continue;
            }
            final String name = delta.id() != null ? delta.id() : delta.title();
            for (final String mention : SpecReferences.mentions(delta.text())) {
                if (!capabilitiesById.containsKey(mention) && !definedByDelta.contains(mention)
                        && !mention.equals(delta.id()) && reported.add(delta.capability() + "\n" + name + "\n" + mention)) {
                    findings.add(new Finding(Kind.DANGLING_REFERENCE, delta.capability(), name,
                            "Mentions " + mention + ", which neither the baseline nor this change defines", null, null));
                }
            }
        }

        // Baseline requirements that point at a requirement this change modifies or removes.
        final List<SpecRequirementRef> edges = references.findAllBySnapshotId(baseline.snapshotId());
        for (final Operation operation : operations) {
            final DeltaParser.Operation delta = operation.delta();
            if (delta.id() == null || (delta.type() != DeltaParser.Type.MODIFIED && delta.type() != DeltaParser.Type.REMOVED)) {
                continue;
            }
            for (final SpecRequirementRef edge : edges) {
                if (edge.getToRequirement().equals(delta.id())
                        && !touched.contains(edge.getCapabilityPath() + "\n" + edge.getFromRequirement())) {
                    findings.add(new Finding(Kind.UNADDRESSED_DEPENDENT, edge.getCapabilityPath(), edge.getFromRequirement(),
                            "References " + delta.id() + ", which this change " + delta.type().name().toLowerCase(java.util.Locale.ROOT)
                                    + "s, but is not part of the change", null, null));
                }
            }
        }

        return new Result(baseline.commit(), order(findings));
    }

    /** Findings sorted by kind, capability, requirement and evidence, without duplicates: same input, same output. */
    static List<Finding> order(final List<Finding> findings) {
        return findings.stream()
                .distinct()
                .sorted(Comparator.comparing(Finding::kind)
                        .thenComparing(Finding::capability)
                        .thenComparing(Finding::requirement)
                        .thenComparing(Finding::evidence)
                        .thenComparing(finding -> finding.pullRequest() == null ? 0L : finding.pullRequest()))
                .toList();
    }

    private static List<String> keys(final DeltaParser.Operation delta) {
        return delta.newKey() == null ? List.of(delta.key()) : List.of(delta.key(), delta.newKey());
    }

    private static List<ChangePullRequestDto> open(final ChangePullRequestCollectionDto collection) {
        if (collection == null || collection.getPullRequests() == null) {
            return List.of();
        }
        return collection.getPullRequests().stream()
                .filter(pr -> pr.getState() == ChangePullRequestDto.StateEnum.OPEN)
                .sorted(Comparator.comparing(ChangePullRequestDto::getNumber))
                .toList();
    }

    private static List<Operation> operations(final ChangePullRequestDto pr) {
        final List<Operation> operations = new ArrayList<>();
        if (pr.getFiles() == null) {
            return operations;
        }
        for (final OpenSpecSnapshotFileDto file : pr.getFiles()) {
            if (OpenChangesQueryService.isDeltaSpec(file.getPath())) {
                DeltaParser.parse(file.getPath(), file.getContent())
                        .forEach(operation -> operations.add(new Operation(operation, file.getContent())));
            }
        }
        return operations;
    }
}
