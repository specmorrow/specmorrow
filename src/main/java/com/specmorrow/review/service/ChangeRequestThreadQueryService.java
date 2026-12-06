package com.specmorrow.review.service;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import com.specmorrow.account.AccountDirectory;
import com.specmorrow.account.AccountDirectory.Person;
import com.specmorrow.common.reference.ChangeRequestNumber;
import com.specmorrow.dto.ChangeRequestMessageDto;
import com.specmorrow.dto.ChangeRequestThreadDto;
import com.specmorrow.dto.ChangeReviewSummaryDto;
import com.specmorrow.dto.DecisionActorDto;
import com.specmorrow.dto.MentionRecipientCollectionDto;
import com.specmorrow.dto.MentionRecipientDto;
import com.specmorrow.dto.MessageMentionDto;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.RequirementReviewDto;
import com.specmorrow.dto.SearchMentionRecipientsRequest;
import com.specmorrow.openspec.service.ChangeProposalClaimService;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.entity.ProjectMember;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.repository.ProjectMemberRepository;
import com.specmorrow.project.service.ProjectAccessService;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.ReviewMention;
import com.specmorrow.review.repository.ChangeRequestMessageRepository;
import com.specmorrow.review.repository.ChangeRequestThreadRepository;
import com.specmorrow.review.repository.ReviewMentionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reads change-request threads in a snapshot's source scope and finds the project members a message can mention; see
 * openspec/specs/comment/spec.md (SP-C-0003, SP-C-0006, SP-C-0013, SP-C-0018, SP-C-0021).
 */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ChangeRequestThreadQueryService {
    static final int LIMIT = 20;
    private final ReviewSummaries reviews;
    private final ProjectAccessService access;
    private final ChangeRequestThreadRepository threads;
    private final ChangeRequestMessageRepository messages;
    private final ReviewMentionRepository mentions;
    private final ReviewActors actors;
    private final ProjectMemberRepository members;
    private final AccountDirectory directory;
    private final ChangeProposalClaimService proposals;

    /** The project, revision and source a thread operation runs against. */
    public record Scope(Project project, OpenSpecSnapshotDto snapshot, Long pullRequest) { }

    public List<ChangeRequestThreadDto> list(final String ref, final String sha, final String subject,
            final String changePath, final Long pullRequest, final Long sourceRepository) {
        final OpenSpecSnapshotDto snapshot = reviews.snapshot(ref, sha, subject, pullRequest, sourceRepository);
        final Project project = access.requireAccess(ref, subject);
        // Only active or PR changes in this snapshot have threads to show; archived and unknown changes are not disclosed.
        final List<ChangeReviewSummaryDto> summaries = reviews.summaries(project, snapshot, pullRequest);
        final ChangeReviewSummaryDto change = summaries.stream()
                .filter(item -> item.getChangePath().equals(changePath)).findFirst().orElseThrow(ProjectNotFoundException::new);
        final List<ChangeRequestThread> found = reviews.threads(project, snapshot.getRepositoryId(), pullRequest).stream()
                .filter(item -> item.getPath().startsWith(changePath + "/")).toList();
        return map(found, hashes(List.of(change)), reviews.versions(project, snapshot, pullRequest, summaries)).stream()
                .sorted(Comparator.comparing(ChangeRequestThreadQueryService::lastActivity).reversed()).toList();
    }

    /** The project members a message can mention (SP-C-0013). */
    public MentionRecipientCollectionDto searchMentionRecipients(final String ref, final String subject, final SearchMentionRecipientsRequest request) {
        final Project project = access.requireAccess(ref, subject);
        // Only those who can write messages look members up; an administrator who has not joined gets the unknown-project 404.
        if (!access.isMember(project, subject)) {
            throw new ProjectNotFoundException();
        }
        final String prefix = request.getPrefix().toLowerCase(Locale.ROOT);
        final Set<String> subjects = new LinkedHashSet<>(List.of(project.getOwnerSubject()));
        members.findAllByProjectAndDeletedAtAfterOrderByCreatedAtAscSubjectAsc(project, Instant.now()).stream()
                .map(ProjectMember::getSubject).forEach(subjects::add);
        // shortcut: one Keycloak read per member on every search; add a request cache or directory query when projects grow large.
        final List<Person> matches = directory.enabled(subjects).stream()
                .filter(person -> person.username().toLowerCase(Locale.ROOT).startsWith(prefix)
                        || person.displayName().toLowerCase(Locale.ROOT).startsWith(prefix))
                .sorted(Comparator.comparing(Person::username).thenComparing(Person::subject)).toList();
        return new MentionRecipientCollectionDto().hasMore(matches.size() > LIMIT).recipients(matches.stream().limit(LIMIT)
                .map(person -> new MentionRecipientDto().subject(person.subject()).username(person.username()).displayName(person.displayName()))
                .toList());
    }

    Scope scope(final Project project, final String ref, final String sha, final String subject, final Long pullRequest, final Long sourceRepository) {
        return new Scope(project, reviews.snapshot(ref, sha, subject, pullRequest, sourceRepository), pullRequest);
    }

    /** The thread with this reference in the scope's project and source, or a non-disclosing 404. */
    ChangeRequestThread thread(final Scope scope, final String ref) {
        return threads.findByInternalRefAndDeletedAtAfter(ref, Instant.now()).filter(thread -> inScope(scope, thread))
                .orElseThrow(ProjectNotFoundException::new);
    }

    static boolean inScope(final Scope scope, final ChangeRequestThread thread) {
        return thread.getProject().equals(scope.project()) && thread.getRepositoryId() == scope.snapshot().getRepositoryId()
                && Objects.equals(thread.getPullRequest(), scope.pullRequest());
    }

    ChangeRequestThreadDto get(final Scope scope, final ChangeRequestThread thread) {
        final List<ChangeReviewSummaryDto> summaries = reviews.summaries(scope.project(), scope.snapshot(), scope.pullRequest());
        return map(List.of(thread), hashes(summaries), reviews.versions(scope.project(), scope.snapshot(), scope.pullRequest(), summaries)).getFirst();
    }

    private Map<List<String>, String> hashes(final List<ChangeReviewSummaryDto> changes) {
        return changes.stream().flatMap(change -> change.getRequirements().stream())
                .collect(Collectors.toMap(item -> List.of(item.getPath(), item.getRequirement()), RequirementReviewDto::getContentHash, (a, b) -> a));
    }

    private List<ChangeRequestThreadDto> map(final List<ChangeRequestThread> found, final Map<List<String>, String> current, final ContentVersions versions) {
        if (found.isEmpty()) {
            return List.of();
        }
        final Function<String, DecisionActorDto> names = actors.resolver();
        final Map<ChangeRequestThread, List<ChangeRequestMessageDto>> byThread = new HashMap<>();
        final List<ChangeRequestMessage> saved = messages.findAllByThreadInAndDeletedAtAfterOrderByIdAsc(found, Instant.now());
        final Map<ChangeRequestMessage, List<MessageMentionDto>> mentioned = new HashMap<>();
        for (final ReviewMention mention : mentions.findAllByMessageInAndKindAndDeletedAtAfterOrderBySpanStartAsc(saved, ReviewMention.MENTION, Instant.now())) {
            mentioned.computeIfAbsent(mention.getMessage(), key -> new java.util.ArrayList<>()).add(new MessageMentionDto().subject(mention.getRecipient())
                    .username(mention.getUsername()).displayName(mention.getDisplayName()).start(mention.getSpanStart()).end(mention.getSpanEnd()));
        }
        for (final ChangeRequestMessage message : saved) {
            byThread.computeIfAbsent(message.getThread(), key -> new java.util.ArrayList<>()).add(new ChangeRequestMessageDto()
                    .ref(message.getInternalRef()).mentions(mentioned.getOrDefault(message, List.of()))
                    .kind(ChangeRequestMessageDto.KindEnum.fromValue(message.getKind())).body(message.getBody())
                    .status(message.getStatus() == null ? null : ChangeRequestMessageDto.StatusEnum.fromValue(message.getStatus()))
                    .author(names.apply(message.getAuthor())).createdAt(message.getCreatedAt()));
        }
        final Map<Long, List<Long>> proposed = proposals.pullRequestsByThread(found.stream().map(ChangeRequestThread::getId).toList());
        return found.stream().map(thread -> new ChangeRequestThreadDto().ref(thread.getInternalRef())
                .number(thread.getNumber() == null ? null : ChangeRequestNumber.format(thread.getNumber()))
                .proposals(proposed.getOrDefault(thread.getId(), List.of())).kind(ChangeRequestThreadDto.KindEnum.fromValue(thread.getKind())).path(thread.getPath())
                .requirement(thread.getRequirement()).contentVersion(versions.of(thread.getPath(), thread.getRequirement(), thread.getContentHash())).status(ChangeRequestThreadDto.StatusEnum.fromValue(thread.getStatus()))
                .outdated(!thread.getContentHash().equals(current.get(List.of(thread.getPath(), thread.getRequirement()))))
                .quote(thread.getQuote()).suggestion(thread.getSuggestion()).requestedText(thread.getRequestedText())
                .requestedBy(names.apply(thread.getRequestedBy())).enteredBy(thread.getEnteredBy() == null ? null : names.apply(thread.getEnteredBy()))
                .requestedAt(thread.getCreatedAt())
                .messages(byThread.getOrDefault(thread, List.of()))).toList();
    }

    private static Instant lastActivity(final ChangeRequestThreadDto thread) {
        return thread.getMessages().isEmpty() ? thread.getRequestedAt() : thread.getMessages().getLast().getCreatedAt();
    }
}
