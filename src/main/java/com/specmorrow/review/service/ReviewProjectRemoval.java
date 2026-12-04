package com.specmorrow.review.service;

import java.time.Instant;
import java.util.List;

import com.specmorrow.common.entity.DeletedReason;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.service.ProjectRemovalListener;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.repository.ChangeRequestMessageRepository;
import com.specmorrow.review.repository.ChangeRequestThreadRepository;
import com.specmorrow.review.repository.ChangeRequesterRepository;
import com.specmorrow.review.repository.RequirementDecisionRepository;
import com.specmorrow.review.repository.ReviewMentionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** Deletes entity by entity, not with a bulk update, so Envers records each removal and its actor (sp-020). */
@Service
@RequiredArgsConstructor
public class ReviewProjectRemoval implements ProjectRemovalListener {
    private final RequirementDecisionRepository decisions;
    private final ChangeRequestThreadRepository threads;
    private final ChangeRequestMessageRepository messages;
    private final ReviewMentionRepository mentions;
    private final ChangeRequesterRepository requesters;

    @Override
    public void projectRemoved(final Project project, final Instant at) {
        final List<ChangeRequestThread> projectThreads = threads.findAllByProjectAndDeletedAtAfter(project, at);
        final List<ChangeRequestMessage> projectMessages = projectThreads.isEmpty()
                ? List.of() : messages.findAllByThreadInAndDeletedAtAfterOrderByIdAsc(projectThreads, at);
        if (!projectMessages.isEmpty()) {
            mentions.findAllByMessageInAndDeletedAtAfter(projectMessages, at).forEach(mention -> mention.delete(at, DeletedReason.ARCHIVED));
        }
        projectMessages.forEach(message -> message.delete(at, DeletedReason.ARCHIVED));
        projectThreads.forEach(thread -> thread.delete(at, DeletedReason.ARCHIVED));
        decisions.findAllByProjectAndDeletedAtAfter(project, at).forEach(decision -> decision.delete(at, DeletedReason.ARCHIVED));
        requesters.findAllByProjectAndDeletedAtAfter(project, at).forEach(requester -> requester.delete(at, DeletedReason.ARCHIVED));
    }
}
