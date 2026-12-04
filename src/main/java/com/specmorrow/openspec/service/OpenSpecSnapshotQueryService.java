package com.specmorrow.openspec.service;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.specmorrow.dto.OpenSpecPriorSpecDto;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.dto.OpenSpecSnapshotSummaryDto;
import com.specmorrow.openspec.entity.OpenSpecSnapshot;
import com.specmorrow.openspec.entity.OpenSpecSnapshotPriorSpec;
import com.specmorrow.openspec.mapper.OpenSpecSnapshotMapper;
import com.specmorrow.openspec.repository.OpenSpecSnapshotFileRepository;
import com.specmorrow.openspec.repository.OpenSpecSnapshotPriorSpecRepository;
import com.specmorrow.openspec.repository.OpenSpecSnapshotRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class OpenSpecSnapshotQueryService {
    private final ProjectAccessService access;
    private final OpenSpecSnapshotRepository snapshots;
    private final OpenSpecSnapshotFileRepository files;
    private final OpenSpecSnapshotPriorSpecRepository priorSpecs;
    private final OpenSpecSnapshotMapper mapper;

    public List<OpenSpecSnapshotSummaryDto> list(final String ref, final String subject) {
        final Project project = access.requireAccess(ref, subject);
        return snapshots.findAllByProjectOrderBySyncedAtDesc(project).stream()
                .map(mapper::summary)
                .toList();
    }

    public OpenSpecSnapshotDto get(final String ref, final String sha, final String subject) {
        final Project project = access.requireAccess(ref, subject);
        final OpenSpecSnapshot snapshot =
                snapshots
                        .findByProjectAndSourceCommitSha(project, sha)
                        .orElseThrow(ProjectNotFoundException::new);
        return mapper.snapshot(snapshot, files.findAllBySnapshotOrderByPathAsc(snapshot));
    }

    /** One path's distinct contents across the project's saved snapshots of a repository, newest first; no access check. */
    public List<OpenSpecSnapshotFileDto> savedFiles(final Project project, final long repositoryId, final String path) {
        final java.util.Set<String> seen = new java.util.HashSet<>();
        return files.findAllBySnapshotProjectAndSnapshotRepositoryIdAndPathOrderBySnapshotSyncedAtDesc(project, repositoryId, path).stream()
                .filter(file -> seen.add(file.getContentHash())).map(mapper::file).toList();
    }

    public List<OpenSpecPriorSpecDto> priorSpecs(
            final String ref, final String sha, final String archive, final String subject) {
        final Project project = access.requireAccess(ref, subject);
        final OpenSpecSnapshot snapshot =
                snapshots.findByProjectAndSourceCommitSha(project, sha).orElseThrow(ProjectNotFoundException::new);
        return priorSpecs.findAllBySnapshotAndArchiveOrderByPathAsc(snapshot, archive).stream()
                .map(mapper::prior)
                .toList();
    }

    /** Available prior specs of one snapshot, keyed by archive folder; no access check (SP-RV-0035). */
    public Map<String, List<OpenSpecPriorSpecDto>> priorSpecsForSnapshot(final Project project, final String sha) {
        return snapshots.findByProjectAndSourceCommitSha(project, sha).map(snapshot -> priorSpecs.findAllBySnapshot(snapshot).stream()
                .filter(OpenSpecSnapshotPriorSpec::isAvailable)
                .collect(Collectors.groupingBy(OpenSpecSnapshotPriorSpec::getArchive, Collectors.mapping(mapper::prior, Collectors.toList()))))
                .orElse(Map.of());
    }
}
