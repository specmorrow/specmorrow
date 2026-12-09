package com.specmorrow.review.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import com.specmorrow.common.reference.ChangeRequestNumber;
import com.specmorrow.dto.ChangeRequesterDto;
import com.specmorrow.dto.DecisionActorDto;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.ChangeRequester;
import com.specmorrow.review.repository.ChangeRequesterRepository;
import com.specmorrow.review.repository.LinkedRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The requesters of a project's changes: the assigned requester, else the requester of the lowest-numbered change request
 * a proposal of the change answers, read through the link and never stored; see openspec/specs/review/spec.md (SP-RV-0052).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ChangeRequesterQueryService {
    private final ProjectAccessService access;
    private final ChangeRequesterRepository requesters;
    private final ReviewActors actors;

    public List<ChangeRequesterDto> list(final String ref, final String subject) {
        final Project project = access.requireAccess(ref, subject);
        final Function<String, DecisionActorDto> names = actors.resolver();
        final Instant now = Instant.now();
        final Map<String, ChangeRequesterDto> byChange = new LinkedHashMap<>();
        // The query orders by number within a change, so the first row of each change is the oldest request.
        requesters.findLinkedRequests(project, now).forEach(link -> byChange.putIfAbsent(link.change(), derived(link, names)));
        requesters.findAllByProjectAndRequesterIsNotNullAndDeletedAtAfterOrderByChangeNameAsc(project, now)
                .forEach(row -> byChange.put(row.getChangeName(), dto(row, names)));
        return byChange.values().stream().sorted(Comparator.comparing(ChangeRequesterDto::getChange)).toList();
    }

    /** The requester a change's linked change request gives it, for a change that has no assigned requester. */
    Optional<ChangeRequesterDto> derived(final Project project, final String change) {
        return requesters.findLinkedRequests(project, Instant.now()).stream().filter(link -> link.change().equals(change)).findFirst()
                .map(link -> derived(link, actors.resolver()));
    }

    ChangeRequesterDto dto(final ChangeRequester row) {
        return dto(row, actors.resolver());
    }

    private static ChangeRequesterDto derived(final LinkedRequest link, final Function<String, DecisionActorDto> names) {
        return new ChangeRequesterDto().change(link.change()).requester(names.apply(link.requester()))
                .changeRequest(ChangeRequestNumber.format(link.number()));
    }

    private static ChangeRequesterDto dto(final ChangeRequester row, final Function<String, DecisionActorDto> names) {
        return new ChangeRequesterDto().change(row.getChangeName()).requester(row.getRequester() == null ? null : names.apply(row.getRequester()))
                .setBy(names.apply(row.getSetBy())).setAt(row.getCreatedAt());
    }
}
