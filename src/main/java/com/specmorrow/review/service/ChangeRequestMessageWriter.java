package com.specmorrow.review.service;

import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;

import com.specmorrow.common.exception.IdempotencyKeyReusedException;
import com.specmorrow.common.fingerprint.ContentFingerprint;
import com.specmorrow.common.service.IdempotencyClaimService;
import com.specmorrow.common.service.IdempotencyClaimService.Claim;
import com.specmorrow.dto.ChangeRequestThreadDto;
import com.specmorrow.dto.MentionRequest;
import com.specmorrow.project.configuration.ProjectIdempotencyProperties;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.repository.ChangeRequestMessageRepository;
import com.specmorrow.review.service.ChangeRequestThreadQueryService.Scope;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** Shared by the discussion, reply and status operations: member check, idempotent replay, and one thread message with its mentions. */
@Service
@Transactional
@RequiredArgsConstructor
public class ChangeRequestMessageWriter {
    private final ProjectAccessService access;
    private final ChangeRequestThreadQueryService reads;
    private final IdempotencyClaimService claims;
    private final ProjectIdempotencyProperties idempotencyProperties;
    private final JsonMapper json;
    private final ChangeRequestMessageRepository messages;
    private final MessageMentionWriter mentions;

    /** What a write needs: the thread in scope, who writes it, and the claim to stamp on the new message. */
    record Write(Scope scope, ChangeRequestThread thread, String subject, Long claimId) { }

    /** Appends a message; {@code text} is its stripped body, which {@code mentioned} refer to. */
    ChangeRequestThreadDto write(final ChangeRequestTarget target, final String operation, final Object request,
            final String text, final List<MentionRequest> mentioned, final Function<Write, ChangeRequestMessage> action) {
        return run(target, operation, request, text, mentioned,
                (scope, claimId) -> action.apply(new Write(scope, reads.thread(scope, target.thread()), target.subject(), claimId)));
    }

    /** Creates a thread and its opening message; {@code create} returns both, the message unsaved. */
    ChangeRequestThreadDto start(final ChangeRequestTarget target, final String operation, final Object request,
            final String text, final List<MentionRequest> mentioned, final BiFunction<Scope, Write, ChangeRequestMessage> create) {
        return run(target, operation, request, text, mentioned, (scope, claimId) -> create.apply(scope, new Write(scope, null, target.subject(), claimId)));
    }

    private ChangeRequestThreadDto run(final ChangeRequestTarget target, final String operation, final Object request,
            final String text, final List<MentionRequest> mentioned, final BiFunction<Scope, Long, ChangeRequestMessage> action) {
        final Project project = access.requireMember(target.ref(), target.subject());
        final Scope scope = reads.scope(project, target.ref(), target.sha(), target.subject(), target.pullRequest(), target.sourceRepository());
        final String fingerprint = target.idempotencyKey() == null ? null
                : ContentFingerprint.hmacSha256Hex(idempotencyProperties.getPepper(), json.writeValueAsString(request));
        final Claim claim = claims.claim(target.idempotencyKey(), operation, fingerprint);
        if (claim.isReplay()) {
            // ADR sp-013: scope first, so a key reused on someone else's thread is a 404 rather than a disclosing 409.
            final ChangeRequestThread replayed = messages.findByClaimId(claim.claimedId()).map(ChangeRequestMessage::getThread)
                    .filter(thread -> ChangeRequestThreadQueryService.inScope(scope, thread)
                            && (target.thread() == null || thread.getInternalRef().equals(target.thread())))
                    .orElseThrow(ProjectNotFoundException::new);
            if (claim.contentMismatch()) {
                throw new IdempotencyKeyReusedException();
            }
            return reads.get(scope, replayed);
        }
        // Mentions are checked only for a new request, after the thread and permission checks: a replay returns what was saved,
        // even if a recipient changed since (ADR sp-013), and a refusal rolls the claim back so a corrected retry is a new request.
        final ChangeRequestMessage unsaved = action.apply(scope, claim.claimedId());
        final List<MessageMentionWriter.Resolved> resolved = mentions.resolve(project, text, mentioned);
        final ChangeRequestMessage message = messages.saveAndFlush(unsaved);
        mentions.save(message, resolved);
        return reads.get(scope, message.getThread());
    }
}
