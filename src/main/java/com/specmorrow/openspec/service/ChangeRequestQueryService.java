package com.specmorrow.openspec.service;

import com.specmorrow.common.reference.ChangeRequestNumber;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Reads one change request by its number for the knowledge tools (SP-K-0020, SP-K-0023). */
@Service
@RequiredArgsConstructor
public class ChangeRequestQueryService {
    private final ProjectAccessService access;
    private final ChangeRequestSource source;

    /**
     * An unknown project, number or discussion, and a caller outside the project, all give the same not-found answer, so the
     * answer tells nothing about which of them it was (sp-019).
     */
    public ChangeRequestSource.View get(final String project, final String subject, final String number, final boolean externalReviewer) {
        final Project found = access.requireAccess(project, subject);
        final int parsed = ChangeRequestNumber.parse(number).orElseThrow(ProjectNotFoundException::new);
        final ChangeRequestSource.View view = source.find(found, subject, parsed).orElseThrow(ProjectNotFoundException::new);
        return externalReviewer ? redacted(view) : view;
    }

    // An external reviewer reads requirements without their scenarios, as everywhere else (sp-017).
    private static ChangeRequestSource.View redacted(final ChangeRequestSource.View view) {
        return new ChangeRequestSource.View(view.number(), view.path(), view.requirement(), view.status(), view.outdated(), view.quote(),
                view.suggestion(), view.reason(), requirementsOnly(view.requestedText()), requirementsOnly(view.currentText()), view.requester(),
                view.replies(), view.proposals());
    }

    private static String requirementsOnly(final String text) {
        return text == null ? null : ScenarioRedaction.requirementsOnly(text);
    }
}
