package com.specmorrow.openspec.service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.specmorrow.dto.ChangePullRequestCollectionDto;
import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Lists open change pull requests with the requirements they touch (SP-K-0009), from the latest saved discovery. */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class OpenChangesQueryService {
    private final PullRequestQueryService pullRequests;

    /** {@code requirement} is the ID, or the title when the heading had none. */
    public record Touch(String capability, DeltaParser.Type operation, String requirement, String renamedTo) { }

    /** {@code analysable} is false when the change content has not been imported yet. */
    public record OpenChange(long number, String title, String url, boolean analysable, List<Touch> touches) { }

    public List<OpenChange> openChanges(final String ref, final String subject, final String requirement) {
        final ChangePullRequestCollectionDto collection = pullRequests.list(ref, subject, false);
        return openChanges(collection).stream()
                .map(change -> filter(change, requirement))
                .filter(change -> change != null)
                .toList();
    }

    /** Open PRs of an already read discovery, in PR number order. */
    public List<OpenChange> openChanges(final ChangePullRequestCollectionDto collection) {
        if (collection == null || collection.getPullRequests() == null) {
            return List.of();
        }
        return collection.getPullRequests().stream()
                .filter(pr -> pr.getState() == ChangePullRequestDto.StateEnum.OPEN)
                .sorted(Comparator.comparing(ChangePullRequestDto::getNumber))
                .map(OpenChangesQueryService::toChange)
                .toList();
    }

    static OpenChange toChange(final ChangePullRequestDto pr) {
        final List<OpenSpecSnapshotFileDto> files = pr.getFiles() == null ? List.of() : pr.getFiles();
        final boolean analysable = pr.getError() == null && !files.isEmpty();
        final List<Touch> touches = new ArrayList<>();
        for (final OpenSpecSnapshotFileDto file : files) {
            if (isDeltaSpec(file.getPath())) {
                for (final DeltaParser.Operation operation : DeltaParser.parse(file.getPath(), file.getContent())) {
                    touches.add(new Touch(operation.capability(), operation.type(),
                            operation.id() != null ? operation.id() : operation.title(),
                            operation.newKey() == null ? null : operation.newId() != null ? operation.newId() : operation.newTitle()));
                }
            }
        }
        return new OpenChange(pr.getNumber(), pr.getTitle(), pr.getUrl(), analysable, List.copyOf(touches));
    }

    static boolean isDeltaSpec(final String path) {
        return path != null && path.endsWith("/spec.md") && (path.contains("changes/")) && path.contains("/specs/");
    }

    private static OpenChange filter(final OpenChange change, final String requirement) {
        if (requirement == null || requirement.isBlank()) {
            return change;
        }
        final String wanted = requirement.strip();
        final List<Touch> matching = change.touches().stream()
                .filter(touch -> wanted.equals(touch.requirement()) || wanted.equals(touch.renamedTo()))
                .toList();
        return matching.isEmpty() ? null : new OpenChange(change.number(), change.title(), change.url(), true, matching);
    }
}
