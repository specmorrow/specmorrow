package com.specmorrow.openspec.service;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.specmorrow.dto.ProjectDto;
import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.SpecCapability;
import com.specmorrow.openspec.entity.SpecRequirement;
import com.specmorrow.openspec.entity.SpecRequirementRef;
import com.specmorrow.openspec.exception.InvalidKnowledgeRequestException;
import com.specmorrow.openspec.exception.NoIndexedBaselineException;
import com.specmorrow.openspec.repository.OpenSpecSnapshotRepository;
import com.specmorrow.openspec.repository.SpecCapabilityRepository;
import com.specmorrow.openspec.repository.SpecRequirementRefRepository;
import com.specmorrow.openspec.repository.SpecRequirementRepository;
import com.specmorrow.openspec.repository.SpecRequirementSearchRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.project.service.ProjectQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.json.JsonMapper;

/**
 * Answers knowledge questions from a project's latest fully indexed baseline (SP-K-0003 to SP-K-0008, SP-K-0018). Every
 * method except {@link #listProjects} starts with the project access gate (sp-027). {@code withoutScenarios} is true
 * for a caller holding only the external reviewer role (SP-K-0004).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class SpecKnowledgeQueryService {
    public static final int SEARCH_DEFAULT = 10;
    public static final int SEARCH_MAX = 25;
    public static final int READ_MAX_KEYS = 20;
    public static final int RELATED_MAX_DEPTH = 2;
    private static final int PURPOSE_SUMMARY = 240;
    private static final TypeReference<List<SpecRequirementParser.Scenario>> SCENARIOS = new TypeReference<>() { };

    private final ProjectQueryService projectQueries;
    private final ProjectAccessService access;
    private final OpenSpecSnapshotRepository snapshots;
    private final SpecCapabilityRepository capabilities;
    private final SpecRequirementRepository requirements;
    private final SpecRequirementRefRepository references;
    private final SpecRequirementSearchRepository search;
    private final JsonMapper json;

    public record ProjectEntry(String ref, String name, boolean member, String baselineCommit, String note) { }

    public record CapabilityEntry(String path, String sidebarLabel, String purpose, int requirementCount) { }

    public record Catalogue(String baselineCommit, List<CapabilityEntry> capabilities) { }

    /** {@code scenarios} is null when the caller may not see them. */
    public record RequirementView(String id, String capability, String title, String text,
            List<SpecRequirementParser.Scenario> scenarios) { }

    public record SearchResult(String baselineCommit, List<RequirementView> results) { }

    /** Identifies one requirement by ID, or by capability and title. */
    public record RequirementRef(
            @JsonProperty(required = false) String id,
            @JsonProperty(required = false) String capability,
            @JsonProperty(required = false) String title) { }

    public record RequirementsResult(String baselineCommit, List<RequirementView> found, List<String> notFound,
            boolean partial, Integer next) { }

    public record SpecResult(String baselineCommit, String capability, String purpose, List<RequirementView> requirements,
            boolean partial, Integer next) { }

    /** {@code text} is set only at distance 1. */
    public record Neighbor(String id, String capability, String title, int distance, String text) { }

    public record RelatedResult(String baselineCommit, String id, List<Neighbor> related, boolean partial) { }

    /** The latest indexed baseline of an accessible project. */
    public record Baseline(Project project, long snapshotId, String commit) { }

    public List<ProjectEntry> listProjects(final String subject, final boolean administrator) {
        final List<ProjectEntry> entries = new ArrayList<>();
        for (final ProjectDto dto : projectQueries.listAccessible(subject, administrator)) {
            final Project project = access.requireAccess(dto.getInternalRef(), subject);
            final String commit = latest(project) == null ? null : latest(project).getSourceCommitSha();
            entries.add(new ProjectEntry(dto.getInternalRef(), dto.getName(), Boolean.TRUE.equals(dto.getMember()), commit,
                    commit == null ? "No baseline is available yet" : null));
        }
        entries.sort(Comparator.comparing((ProjectEntry entry) -> entry.name().toLowerCase(java.util.Locale.ROOT))
                .thenComparing(ProjectEntry::ref));
        return entries;
    }

    public Baseline baseline(final String ref, final String subject) {
        final Project project = access.requireAccess(ref, subject);
        final OpenSpecSnapshot snapshot = latest(project);
        if (snapshot == null) {
            throw new NoIndexedBaselineException();
        }
        return new Baseline(project, snapshot.getId(), snapshot.getSourceCommitSha());
    }

    public Catalogue catalogue(final String ref, final String subject) {
        final Baseline baseline = baseline(ref, subject);
        final List<CapabilityEntry> entries = capabilities.findAllBySnapshotIdOrderByPathAsc(baseline.snapshotId()).stream()
                .map(capability -> new CapabilityEntry(capability.getPath(), capability.getSidebarLabel(),
                        summary(capability), capability.getRequirementCount()))
                .toList();
        return new Catalogue(baseline.commit(), entries);
    }

    public SearchResult search(final String ref, final String subject, final String query, final String capabilityPrefix,
            final Integer limit) {
        if (query == null || query.isBlank()) {
            throw new InvalidKnowledgeRequestException("query is required");
        }
        final int size = limit == null ? SEARCH_DEFAULT : Math.min(Math.max(limit, 1), SEARCH_MAX);
        final Baseline baseline = baseline(ref, subject);
        final List<Long> ids = search.search(baseline.snapshotId(), query, capabilityPrefix, size).stream()
                .map(SpecRequirementSearchRepository.Hit::id)
                .toList();
        final Map<Long, SpecRequirement> byId = new HashMap<>();
        requirements.findAllById(ids).forEach(row -> byId.put(row.getId(), row));
        // Search results never carry scenarios (SP-K-0006).
        final List<RequirementView> results = ids.stream().map(byId::get).map(row -> view(row, false)).toList();
        return new SearchResult(baseline.commit(), results);
    }

    public RequirementsResult getRequirements(final String ref, final String subject, final List<RequirementRef> wanted,
            final boolean withoutScenarios) {
        if (wanted == null || wanted.isEmpty() || wanted.size() > READ_MAX_KEYS) {
            throw new InvalidKnowledgeRequestException("ask for between 1 and " + READ_MAX_KEYS + " requirements");
        }
        final Baseline baseline = baseline(ref, subject);
        final List<RequirementView> found = new ArrayList<>();
        final List<String> notFound = new ArrayList<>();
        for (final RequirementRef item : wanted) {
            final List<SpecRequirement> rows = lookup(baseline.snapshotId(), item);
            if (rows.isEmpty()) {
                notFound.add(describe(item));
            }
            rows.forEach(row -> found.add(view(row, !withoutScenarios)));
        }
        final ResponseBudget.Slice<RequirementView> slice = ResponseBudget.slice(found, 0, SpecKnowledgeQueryService::size);
        return new RequirementsResult(baseline.commit(), slice.items(), notFound, slice.partial(), slice.next());
    }

    public SpecResult readSpec(final String ref, final String subject, final String capability, final Integer from,
            final boolean withoutScenarios) {
        if (capability == null || capability.isBlank()) {
            throw new InvalidKnowledgeRequestException("capability is required");
        }
        final int start = from == null ? 0 : from;
        if (start < 0) {
            throw new InvalidKnowledgeRequestException("from must not be negative");
        }
        final Baseline baseline = baseline(ref, subject);
        final SpecCapability row = capabilities.findAllBySnapshotIdOrderByPathAsc(baseline.snapshotId()).stream()
                .filter(candidate -> candidate.getPath().equals(capability))
                .findFirst()
                .orElseThrow(() -> new InvalidKnowledgeRequestException("unknown capability " + capability));
        final List<RequirementView> all = requirements
                .findAllBySnapshotIdAndCapabilityPathOrderByOrdinalAsc(baseline.snapshotId(), capability).stream()
                .map(requirement -> view(requirement, !withoutScenarios))
                .toList();
        final ResponseBudget.Slice<RequirementView> slice = ResponseBudget.slice(all, start, SpecKnowledgeQueryService::size);
        return new SpecResult(baseline.commit(), capability, row.getPurpose(), slice.items(), slice.partial(), slice.next());
    }

    public RelatedResult related(final String ref, final String subject, final String id, final Integer depth,
            final boolean withoutScenarios) {
        final int levels = depth == null ? 1 : depth;
        if (levels < 1 || levels > RELATED_MAX_DEPTH) {
            throw new InvalidKnowledgeRequestException("depth must be between 1 and " + RELATED_MAX_DEPTH);
        }
        final Baseline baseline = baseline(ref, subject);
        final List<SpecRequirement> roots = requirements.findAllBySnapshotIdAndRequirementIdIn(baseline.snapshotId(), List.of(id));
        if (roots.isEmpty()) {
            throw new InvalidKnowledgeRequestException("unknown requirement " + id);
        }
        final List<SpecRequirementRef> edges = references.findAllBySnapshotId(baseline.snapshotId());
        final Map<String, Set<String>> outgoing = new HashMap<>();
        final Map<String, Set<String>> incoming = new HashMap<>();
        for (final SpecRequirementRef edge : edges) {
            outgoing.computeIfAbsent(edge.getFromRequirement(), key -> new LinkedHashSet<>()).add(edge.getToRequirement());
            incoming.computeIfAbsent(edge.getToRequirement(), key -> new LinkedHashSet<>()).add(edge.getFromRequirement());
        }
        // Nodes are requirement keys; an ID resolves to the key(s) that define it.
        final Map<String, Integer> distance = new LinkedHashMap<>();
        final Deque<String> queue = new ArrayDeque<>();
        roots.forEach(root -> {
            distance.put(root.getRequirementKey(), 0);
            queue.add(root.getRequirementKey());
        });
        final Map<String, String> idOfKey = new HashMap<>();
        roots.forEach(root -> idOfKey.put(root.getRequirementKey(), root.getRequirementId()));
        while (!queue.isEmpty()) {
            final String key = queue.poll();
            final int here = distance.get(key);
            if (here == levels) {
                continue;
            }
            final Set<String> next = new LinkedHashSet<>();
            next.addAll(neighbourKeys(outgoing.getOrDefault(key, Set.of()), baseline.snapshotId()));
            final String ownId = idOfKey.get(key) != null ? idOfKey.get(key) : idOf(baseline.snapshotId(), key);
            if (ownId != null) {
                next.addAll(incoming.getOrDefault(ownId, Set.of()));
            }
            for (final String neighbour : next) {
                if (!distance.containsKey(neighbour)) {
                    distance.put(neighbour, here + 1);
                    queue.add(neighbour);
                }
            }
        }
        final Map<String, SpecRequirement> rows = new HashMap<>();
        requirements.findAllBySnapshotIdAndRequirementKeyIn(baseline.snapshotId(), distance.keySet())
                .forEach(row -> rows.putIfAbsent(row.getRequirementKey(), row));
        final List<Neighbor> neighbours = distance.entrySet().stream()
                .filter(entry -> entry.getValue() > 0 && rows.containsKey(entry.getKey()))
                .map(entry -> {
                    final SpecRequirement row = rows.get(entry.getKey());
                    return new Neighbor(row.getRequirementId(), row.getCapabilityPath(), row.getTitle(), entry.getValue(),
                            entry.getValue() == 1 ? row.getBody() : null);
                })
                .sorted(Comparator.comparingInt(Neighbor::distance).thenComparing(Neighbor::capability)
                        .thenComparing(neighbour -> neighbour.id() == null ? "" : neighbour.id())
                        .thenComparing(Neighbor::title))
                .toList();
        final ResponseBudget.Slice<Neighbor> slice = ResponseBudget.slice(neighbours, 0,
                neighbour -> neighbour.title().length() + (neighbour.text() == null ? 0 : neighbour.text().length()) + 64);
        return new RelatedResult(baseline.commit(), id, slice.items(), slice.partial());
    }

    private Set<String> neighbourKeys(final Set<String> targetIds, final long snapshotId) {
        if (targetIds.isEmpty()) {
            return Set.of();
        }
        final Set<String> keys = new LinkedHashSet<>();
        requirements.findAllBySnapshotIdAndRequirementIdIn(snapshotId, targetIds)
                .forEach(row -> keys.add(row.getRequirementKey()));
        return keys;
    }

    private String idOf(final long snapshotId, final String key) {
        return requirements.findAllBySnapshotIdAndRequirementKeyIn(snapshotId, List.of(key)).stream()
                .map(SpecRequirement::getRequirementId)
                .filter(java.util.Objects::nonNull)
                .findFirst()
                .orElse(null);
    }

    private List<SpecRequirement> lookup(final long snapshotId, final RequirementRef item) {
        if (item.id() != null && !item.id().isBlank()) {
            return requirements.findAllBySnapshotIdAndRequirementIdIn(snapshotId, List.of(item.id().strip()));
        }
        if (item.capability() == null || item.title() == null) {
            throw new InvalidKnowledgeRequestException("give an id, or a capability and a title");
        }
        final String key = SpecRequirementParser.heading(item.capability().strip(), item.title()).key();
        return requirements.findAllBySnapshotIdAndCapabilityPathAndRequirementKey(snapshotId, item.capability().strip(), key);
    }

    private static String describe(final RequirementRef item) {
        return item.id() != null && !item.id().isBlank() ? item.id() : item.capability() + " / " + item.title();
    }

    private OpenSpecSnapshot latest(final Project project) {
        return snapshots.findIndexed(project, PageRequest.of(0, 1)).stream().findFirst().orElse(null);
    }

    private RequirementView view(final SpecRequirement row, final boolean withScenarios) {
        return new RequirementView(row.getRequirementId(), row.getCapabilityPath(), row.getTitle(), row.getBody(),
                withScenarios ? json.readValue(row.getScenarios(), SCENARIOS) : null);
    }

    private static int size(final RequirementView view) {
        int total = view.title().length() + view.text().length() + 64;
        if (view.scenarios() != null) {
            total += view.scenarios().stream().mapToInt(scenario -> scenario.name().length() + scenario.text().length()).sum();
        }
        return total;
    }

    private static String summary(final SpecCapability capability) {
        final String purpose = capability.getPurpose();
        if (purpose == null) {
            return null;
        }
        return purpose.length() <= PURPOSE_SUMMARY ? purpose : purpose.substring(0, PURPOSE_SUMMARY - 1) + "…";
    }
}
