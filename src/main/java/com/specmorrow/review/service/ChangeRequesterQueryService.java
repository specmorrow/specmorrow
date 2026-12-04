package com.specmorrow.review.service;

import java.time.Instant;
import java.util.List;
import java.util.function.Function;

import com.specmorrow.dto.ChangeRequesterDto;
import com.specmorrow.dto.DecisionActorDto;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.ChangeRequester;
import com.specmorrow.review.repository.ChangeRequesterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The requesters of a project's changes; see openspec/specs/review/spec.md (SP-RV-0052). */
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
        return requesters.findAllByProjectAndRequesterIsNotNullAndDeletedAtAfterOrderByChangeNameAsc(project, Instant.now()).stream()
                .map(row -> dto(row, names)).toList();
    }

    ChangeRequesterDto dto(final ChangeRequester row) {
        return dto(row, actors.resolver());
    }

    private static ChangeRequesterDto dto(final ChangeRequester row, final Function<String, DecisionActorDto> names) {
        return new ChangeRequesterDto().change(row.getChangeName()).requester(row.getRequester() == null ? null : names.apply(row.getRequester()))
                .setBy(names.apply(row.getSetBy())).setAt(row.getCreatedAt());
    }
}
