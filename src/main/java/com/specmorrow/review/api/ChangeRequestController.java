package com.specmorrow.review.api;

import java.util.List;

import com.specmorrow.api.CommentApi;
import com.specmorrow.dto.ChangeRequestThreadDto;
import com.specmorrow.dto.MentionRecipientCollectionDto;
import com.specmorrow.dto.ReplyToChangeRequestThreadRequest;
import com.specmorrow.dto.SearchMentionRecipientsRequest;
import com.specmorrow.dto.StartDiscussionThreadRequest;
import com.specmorrow.dto.UpdateChangeRequestThreadStatusRequest;
import com.specmorrow.review.service.ChangeRequestTarget;
import com.specmorrow.review.service.ChangeRequestThreadMutationService;
import com.specmorrow.review.service.ChangeRequestThreadQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequiredArgsConstructor
public class ChangeRequestController implements CommentApi {
    private final ChangeRequestThreadMutationService mutationService;
    private final ChangeRequestThreadQueryService queryService;

    @Override
    @PreAuthorize("isAuthenticated()")
    public MentionRecipientCollectionDto searchProjectMentionRecipients(final String ref, final SearchMentionRecipientsRequest request) {
        return queryService.searchMentionRecipients(ref, subject(), request);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public List<ChangeRequestThreadDto> listChangeRequestThreads(final String ref, final String commitSha, final String changePath,
            final Long pullRequest, final Long sourceRepository) {
        return queryService.list(ref, commitSha, subject(), changePath, pullRequest, sourceRepository);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ChangeRequestThreadDto replyToChangeRequestThread(final String ref, final String commitSha, final String thread,
            final ReplyToChangeRequestThreadRequest request, final String idempotencyKey, final Long pullRequest, final Long sourceRepository) {
        return mutationService.reply(new ChangeRequestTarget(ref, commitSha, subject(), thread, idempotencyKey, pullRequest, sourceRepository), request);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ChangeRequestThreadDto updateChangeRequestThreadStatus(final String ref, final String commitSha, final String thread,
            final UpdateChangeRequestThreadStatusRequest request, final String idempotencyKey, final Long pullRequest, final Long sourceRepository) {
        return mutationService.updateStatus(new ChangeRequestTarget(ref, commitSha, subject(), thread, idempotencyKey, pullRequest, sourceRepository), request);
    }

    @Override
    @PreAuthorize("isAuthenticated()")
    public ChangeRequestThreadDto startDiscussionThread(final String ref, final String commitSha, final StartDiscussionThreadRequest request,
            final String idempotencyKey, final Long pullRequest, final Long sourceRepository) {
        return mutationService.start(new ChangeRequestTarget(ref, commitSha, subject(), null, idempotencyKey, pullRequest, sourceRepository), request);
    }

    private static String subject() {
        return SecurityContextHolder.getContext().getAuthentication().getName();
    }
}
