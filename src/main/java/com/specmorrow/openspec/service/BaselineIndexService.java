package com.specmorrow.openspec.service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.SpecCapability;
import com.specmorrow.openspec.entity.SpecIndexComplete;
import com.specmorrow.openspec.entity.SpecRequirement;
import com.specmorrow.openspec.entity.SpecRequirementRef;
import com.specmorrow.openspec.repository.SpecCapabilityRepository;
import com.specmorrow.openspec.repository.SpecIndexCompleteRepository;
import com.specmorrow.openspec.repository.SpecRequirementRefRepository;
import com.specmorrow.openspec.repository.SpecRequirementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Builds the requirement index of a snapshot's baseline specs (design D2). It runs inside the caller's transaction,
 * so a snapshot is never visible without its index and a parse failure rolls the snapshot save back.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class BaselineIndexService {
    private static final Pattern BASELINE_SPEC = Pattern.compile("^specs/.+/spec\\.md$");

    private final SpecCapabilityRepository capabilities;
    private final SpecRequirementRepository requirements;
    private final SpecRequirementRefRepository references;
    private final SpecIndexCompleteRepository complete;
    private final JsonMapper jsonMapper;

    /** Indexes the snapshot unless it already carries a completeness marker; returns whether it indexed. */
    public boolean indexIfMissing(final OpenSpecSnapshot snapshot, final List<OpenSpecImportService.ImportedFile> files) {
        if (complete.existsBySnapshotId(snapshot.getId())) {
            return false;
        }
        index(snapshot.getId(), files);
        return true;
    }

    public boolean isIndexed(final OpenSpecSnapshot snapshot) {
        return complete.existsBySnapshotId(snapshot.getId());
    }

    private void index(final long snapshotId, final List<OpenSpecImportService.ImportedFile> files) {
        final List<SpecCapability> capabilityRows = new ArrayList<>();
        final List<SpecRequirement> requirementRows = new ArrayList<>();
        final List<SpecRequirementRef> referenceRows = new ArrayList<>();
        final List<OpenSpecImportService.ImportedFile> specs = files.stream()
                .filter(file -> !file.archived() && BASELINE_SPEC.matcher(file.path()).matches())
                .sorted(java.util.Comparator.comparing(OpenSpecImportService.ImportedFile::path))
                .toList();

        // Two passes: references resolve against every ID the whole baseline defines.
        final Map<String, SpecRequirementParser.Spec> parsed = new LinkedHashMap<>();
        for (final OpenSpecImportService.ImportedFile file : specs) {
            parsed.put(DeltaParser.capability(file.path()), SpecRequirementParser.parse(file.path(), file.content()));
        }
        final List<SpecRequirementParser.Requirement> all = parsed.values().stream()
                .flatMap(spec -> spec.requirements().stream())
                .toList();
        final Map<String, Set<String>> resolved = SpecReferences.resolve(all);

        parsed.forEach((capability, spec) -> {
            final Map<String, SpecRequirementParser.Requirement> unique = new LinkedHashMap<>();
            spec.requirements().forEach(requirement -> unique.putIfAbsent(requirement.key(), requirement));
            capabilityRows.add(new SpecCapability(snapshotId, capability, spec.sidebarLabel(), spec.purpose(), unique.size()));
            unique.values().forEach(requirement -> {
                requirementRows.add(new SpecRequirement(snapshotId, capability, requirement.key(), requirement.id(),
                        requirement.title(), requirement.text(), scenariosJson(requirement), requirement.ordinal(),
                        requirement.contentHash()));
                resolved.getOrDefault(requirement.key(), Set.of())
                        .forEach(target -> referenceRows.add(new SpecRequirementRef(snapshotId, capability,
                                requirement.key(), target)));
            });
        });
        capabilities.saveAll(capabilityRows);
        requirements.saveAll(requirementRows);
        references.saveAll(referenceRows);
        complete.save(new SpecIndexComplete(snapshotId, requirementRows.size()));
    }

    private String scenariosJson(final SpecRequirementParser.Requirement requirement) {
        return jsonMapper.writeValueAsString(requirement.scenarios());
    }
}
