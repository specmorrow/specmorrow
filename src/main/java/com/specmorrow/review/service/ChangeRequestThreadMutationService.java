package com.specmorrow.review.service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import com.specmorrow.account.AccountDirectory.Person;
import com.specmorrow.dto.ChangeRequestThreadDto;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.RecordRequirementDecisionRequest;
import com.specmorrow.dto.ReplyToChangeRequestThreadRequest;
import com.specmorrow.dto.StartDiscussionThreadRequest;
import com.specmorrow.dto.UpdateChangeRequestThreadStatusRequest;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.RequirementDecision;
import com.specmorrow.review.exception.ChangeRequestInvalidException;
import com.specmorrow.review.exception.ChangeRequestRequesterOnlyException;
import com.specmorrow.review.exception.ChangeRequestTransitionException;
import com.specmorrow.review.repository.ChangeRequestMessageRepository;
import com.specmorrow.review.repository.ChangeRequestThreadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Starts, opens, replies to and moves change-request threads through their lifecycle; see openspec/specs/comment/spec.md
 * (SP-C-0001, SP-C-0002, SP-C-0004, SP-C-0005, SP-C-0011, SP-C-0018).
 */
@Service
@Transactional
@RequiredArgsConstructor
public class ChangeRequestThreadMutationService {
    static final String BLANK_MESSAGE = "A discussion needs an opening message";
    static final String BLANK_REPLY = "A reply cannot be blank";
    static final String QUOTE_NOT_ALLOWED = "A quote or suggestion can only accompany a change request";
    static final String QUOTE_NOT_FOUND = "The quote does not appear in the requirement text";
    static final String MENTIONS_NOT_ALLOWED = "Mentions can only accompany a change request";
    static final String REQUESTER_NOT_ALLOWED = "A requester can only accompany a change request";
    /** Target status → the statuses it may be reached from. */
    private static final Map<String, Set<String>> ALLOWED = Map.of(
            "ADDRESSED", Set.of("OPEN"),
            "RESOLVED", Set.of("OPEN", "ADDRESSED"),
            "OPEN", Set.of("ADDRESSED", "RESOLVED"));
    private final ChangeRequestMessageWriter writer;
    private final ReviewSummaries reviews;
    private final ChangeRequestThreadRepository threads;
    private final ChangeRequestMessageRepository messages;
    private final MessageMentionWriter mentions;
    private final ChangeRequestNumbers numbers;

    /** Starts a discussion on a requirement without a decision (SP-C-0011). */
    public ChangeRequestThreadDto start(final ChangeRequestTarget target, final StartDiscussionThreadRequest request) {
        // Checked before the idempotency claim so an invalid request never consumes a key.
        if (request.getBody().isBlank()) {
            throw new ChangeRequestInvalidException(BLANK_MESSAGE);
        }
        final String body = request.getBody().strip();
        return writer.start(target, "comment:discussion", request, body, request.getMentions(), (scope, write) -> {
            // Only requirements of active or PR changes in this snapshot can be discussed, as with decisions.
            reviews.summaries(scope.project(), scope.snapshot(), scope.pullRequest()).stream()
                    .flatMap(change -> change.getRequirements().stream())
                    .filter(item -> item.getPath().equals(request.getPath()) && item.getRequirement().equals(request.getRequirement()))
                    .findFirst().orElseThrow(ProjectNotFoundException::new);
            final RequirementAnchors.Anchor anchor = scope.snapshot().getFiles().stream().filter(file -> file.getPath().equals(request.getPath()))
                    .flatMap(file -> (ReviewSummaries.baseline(file.getPath()) ? RequirementAnchors.parseBaseline(file) : RequirementAnchors.parse(file)).stream())
                    .filter(item -> item.requirement().equals(request.getRequirement())).findFirst().orElseThrow(ProjectNotFoundException::new);
            final ChangeRequestThread thread = threads.save(new ChangeRequestThread(scope.project(), scope.snapshot().getRepositoryId(), scope.pullRequest(),
                    anchor.path(), anchor.requirement(), anchor.contentHash(), anchor.content(), write.subject()));
            return new ChangeRequestMessage(thread, "REQUEST", body, null, write.subject(), write.claimId());
        });
    }

    // Checked before the idempotency claim, like the reason, so an invalid request never consumes a key.
    static void checkOutcome(final RecordRequirementDecisionRequest request) {
        if (request.getDecision() != RecordRequirementDecisionRequest.DecisionEnum.CHANGES_REQUESTED
                && (present(request.getQuote()) || present(request.getSuggestion()))) {
            throw new ChangeRequestInvalidException(QUOTE_NOT_ALLOWED);
        }
        // Only a change request opens a thread message, so only its reason can mention anyone (SP-C-0014).
        if (request.getDecision() != RecordRequirementDecisionRequest.DecisionEnum.CHANGES_REQUESTED
                && request.getMentions() != null && !request.getMentions().isEmpty()) {
            throw new ChangeRequestInvalidException(MENTIONS_NOT_ALLOWED);
        }
        if (request.getDecision() != RecordRequirementDecisionRequest.DecisionEnum.CHANGES_REQUESTED && present(request.getRequester())) {
            throw new ChangeRequestInvalidException(REQUESTER_NOT_ALLOWED);
        }
    }

    /**
     * Opens the change-request thread of a CHANGES_REQUESTED decision, naming {@code requester} as its requester when someone else
     * entered it (SP-C-0001, SP-C-0002, SP-C-0016).
     */
    ChangeRequestThread open(final RequirementDecision decision, final OpenSpecSnapshotDto snapshot, final String quote, final String suggestion,
            final List<MessageMentionWriter.Resolved> mentioned, final Person requester) {
        final ChangeRequestMessage opening = opening(decision, requirementText(snapshot, decision), quote, suggestion, requester);
        mentions.save(opening, mentioned);
        if (requester != null) {
            mentions.saveRequester(opening, requester);
        }
        return opening.getThread();
    }

    /** Opens the thread on {@code text}, the requirement section the change was requested on, which may be earlier wording. */
    ChangeRequestThread open(final RequirementDecision decision, final String text, final String quote, final String suggestion) {
        return opening(decision, text, quote, suggestion, null).getThread();
    }

    private ChangeRequestMessage opening(final RequirementDecision decision, final String text, final String quote, final String suggestion,
            final Person requester) {
        final String quoted = present(quote) ? quote.strip() : null;
        if (quoted != null && !plain(text).contains(plain(quoted))) {
            throw new ChangeRequestInvalidException(QUOTE_NOT_FOUND);
        }
        final ChangeRequestThread thread = new ChangeRequestThread(decision, text, quoted, present(suggestion) ? suggestion.strip() : null);
        // The opening message stays the recording member's, as the decision does; only the thread names the requester.
        thread.requestedOnBehalfOf(requester == null ? null : requester.subject());
        thread.numbered(numbers.next(decision.getProject().getId()));
        threads.save(thread);
        return messages.save(new ChangeRequestMessage(thread, "REQUEST", decision.getReason(), null, decision.getDecidedBy(), null));
    }

    // The decision was just recorded against this anchor, so it exists in the snapshot.
    private static String requirementText(final OpenSpecSnapshotDto snapshot, final RequirementDecision decision) {
        return snapshot.getFiles().stream().filter(file -> file.getPath().equals(decision.getPath()))
                .flatMap(file -> (ReviewSummaries.baseline(file.getPath()) ? RequirementAnchors.parseBaseline(file) : RequirementAnchors.parse(file)).stream())
                .filter(anchor -> anchor.requirement().equals(decision.getRequirement()))
                .map(RequirementAnchors.Anchor::content).findFirst().orElse("");
    }

    // The workspace quotes rendered text, so Markdown emphasis markers and line breaks in the source must not defeat the match.
    /** Reduces Markdown source, or text selected from its rendering, to the words a reader sees. */
    static String plain(final String text) {
        return text.replaceAll("\\[([^\\]]*)]\\([^)]*\\)", "$1")
                .replaceAll("(?m)^[ \\t]*(?:[-*+]|\\d+\\.|#{1,6}|>)[ \\t]+", "")
                .replaceAll("\\\\([\\\\`*_{}\\[\\]()#+.!|-])", "$1")
                .replaceAll("[*_`]", "").replaceAll("\\s+", " ").strip();
    }

    private static boolean present(final String value) {
        return value != null && !value.isBlank();
    }

    /** Replies to a change-request thread (SP-C-0004). */
    public ChangeRequestThreadDto reply(final ChangeRequestTarget target, final ReplyToChangeRequestThreadRequest request) {
        // Checked before the idempotency claim so an invalid request never consumes a key.
        if (request.getBody().isBlank()) {
            throw new ChangeRequestInvalidException(BLANK_REPLY);
        }
        final String body = request.getBody().strip();
        return writer.write(target, "comment:reply", request, body, request.getMentions(), write -> new ChangeRequestMessage(
                write.thread(), "REPLY", body, null, write.subject(), write.claimId()));
    }

    /** Moves a change-request thread through its lifecycle (SP-C-0005). */
    public ChangeRequestThreadDto updateStatus(final ChangeRequestTarget target, final UpdateChangeRequestThreadStatusRequest request) {
        final String status = request.getStatus().getValue();
        final String note = request.getNote() == null || request.getNote().isBlank() ? null : request.getNote().strip();
        return writer.write(target, "comment:status", request, note, request.getMentions(), write -> {
            final ChangeRequestThread thread = write.thread();
            // Requester check first: anyone else learns nothing about which transitions are open. The member who entered
            // a request on the requester's behalf may also resolve or reopen it (SP-C-0016).
            if (!"ADDRESSED".equals(status) && !thread.getRequestedBy().equals(write.subject()) && !write.subject().equals(thread.getEnteredBy())) {
                throw new ChangeRequestRequesterOnlyException();
            }
            if (!allowed(thread.getStatus(), status) || "ADDRESSED".equals(status) && "DISCUSSION".equals(thread.getKind())) {
                throw new ChangeRequestTransitionException();
            }
            thread.setStatus(status);
            return new ChangeRequestMessage(thread, "STATUS", note, status, write.subject(), write.claimId());
        });
    }

    static boolean allowed(final String from, final String to) {
        return ALLOWED.get(to).contains(from);
    }
}
