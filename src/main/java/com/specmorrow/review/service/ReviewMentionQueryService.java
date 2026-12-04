package com.specmorrow.review.service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.DecisionActorDto;
import com.specmorrow.dto.OpenSpecSnapshotDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.dto.OpenSpecSnapshotSummaryDto;
import com.specmorrow.dto.ReviewMentionDto;
import com.specmorrow.infra.configuration.security.CallerRoles;
import com.specmorrow.openspec.service.OpenSpecSnapshotQueryService;
import com.specmorrow.openspec.service.PullRequestQueryService;
import com.specmorrow.project.entity.Project;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.entity.ReviewMention;
import com.specmorrow.review.repository.ReviewMentionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The caller's mentions in sources they can read now; see openspec/specs/review/spec.md (SP-RV-0015, SP-RV-0016, SP-RV-0056). */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ReviewMentionQueryService {
    static final int MAX_PAGE_SIZE = 100;
    static final int EXCERPT_LENGTH = 200;
    // A change folder, or specs/<capability> for a baseline spec, as the workspace addresses them.
    private static final Pattern CHANGE = Pattern.compile("^(changes/[^/]+)/.+$|^(specs/.+)/spec\\.md$");
    private final ReviewMentionRepository mentions;
    private final CallerRoles callerRoles;
    private final OpenSpecSnapshotQueryService snapshots;
    private final PullRequestQueryService pullRequests;
    private final ReviewActors actors;

    /** A readable revision of a thread's source: the latest saved snapshot, or an open PR's head. */
    private record Source(String sha, List<OpenSpecSnapshotFileDto> files) { }

    public Page<ReviewMentionDto> list(final String subject, final Pageable pageable) {
        final Pageable page = PageRequest.of(pageable.getPageNumber(), Math.min(pageable.getPageSize(), MAX_PAGE_SIZE));
        final Map<Project, Optional<OpenSpecSnapshotDto>> latest = new HashMap<>();
        final Map<Project, List<ChangePullRequestDto>> open = new HashMap<>();
        final Function<String, DecisionActorDto> names = actors.resolver();
        final List<ReviewMentionDto> readable = new ArrayList<>();
        // shortcut: filters every mention of the caller in memory before paging, so counts never include unreadable sources;
        // move source readability into the query if inboxes grow to thousands of messages.
        final List<ChangeRequestMessage> mentioned = mentions.findReadableMessages(subject, callerRoles.isAdministrator(), Instant.now());
        final List<ChangeRequestMessage> own = mentions.findReadableOwnRequests(subject, callerRoles.isAdministrator(), Instant.now());
        final List<ChangeRequestMessage> onChanges = mentions.findReadableRequestsOnChanges(subject, callerRoles.isAdministrator(), Instant.now());
        // Own requests and requests on the caller's changes share the inbox, once per message, newest first (SP-RV-0054, SP-RV-0056).
        final List<ChangeRequestMessage> candidates = Stream.of(own, onChanges, mentioned).flatMap(List::stream).distinct()
                .sorted(Comparator.comparing(ChangeRequestMessage::getCreatedAt).thenComparing(ChangeRequestMessage::getInternalRef).reversed()).toList();
        final Set<ChangeRequestMessage> ownRequests = Set.copyOf(own);
        final Set<ChangeRequestMessage> onMyChanges = Set.copyOf(onChanges);
        // A change requested on the caller's behalf outranks a mention in the same message (SP-C-0016).
        final Set<ChangeRequestMessage> requested = mentions.findAllByMessageInAndRecipientAndKindAndDeletedAtAfter(candidates, subject,
                ReviewMention.REQUESTER, Instant.now()).stream().map(ReviewMention::getMessage).collect(Collectors.toSet());
        for (final ChangeRequestMessage message : candidates) {
            final ChangeRequestThread thread = message.getThread();
            final Matcher change = CHANGE.matcher(thread.getPath());
            if (!change.matches()) {
                continue;
            }
            final String changePath = change.group(1) != null ? change.group(1) : change.group(2);
            final Optional<Source> source = thread.getPullRequest() == null
                    ? latest.computeIfAbsent(thread.getProject(), project -> latest(project, subject))
                            .filter(snapshot -> snapshot.getRepositoryId() == thread.getRepositoryId())
                            .map(snapshot -> new Source(snapshot.getSourceCommitSha(), snapshot.getFiles()))
                    : open.computeIfAbsent(thread.getProject(), project -> pullRequests.list(project.getInternalRef(), subject, false).getPullRequests())
                            .stream().filter(pr -> pr.getNumber().equals(thread.getPullRequest()) && pr.getRepositoryId() == thread.getRepositoryId())
                            .findFirst().map(pr -> new Source(pr.getHeadSha(), pr.getFiles()));
            // An archived, removed or closed source is no longer readable, so its messages leave the inbox.
            if (source.isEmpty() || source.get().files().stream().noneMatch(file -> !file.getArchived() && file.getPath().startsWith(changePath + "/"))) {
                continue;
            }
            readable.add(new ReviewMentionDto().message(message.getInternalRef())
                    .reason(reason(message, ownRequests, requested, onMyChanges)).author(names.apply(message.getAuthor()))
                    .createdAt(message.getCreatedAt()).excerpt(excerpt(message.getBody()))
                    .projectRef(thread.getProject().getInternalRef()).projectName(thread.getProject().getName())
                    .pullRequest(thread.getPullRequest()).sourceRepository(thread.getRepositoryId()).commitSha(source.get().sha())
                    .changePath(changePath).path(thread.getPath()).requirement(thread.getRequirement()).thread(thread.getInternalRef())
                    .threadKind(ReviewMentionDto.ThreadKindEnum.fromValue(thread.getKind()))
                    .threadStatus(ReviewMentionDto.ThreadStatusEnum.fromValue(thread.getStatus()))
                    .outdated(outdated(thread, source.get().files())));
        }
        final int from = (int) Math.min(page.getOffset(), readable.size());
        return new PageImpl<>(readable.subList(from, Math.min(from + page.getPageSize(), readable.size())), page, readable.size());
    }

    // Own request, then on the caller's behalf, then on the caller's change, then a mention (SP-RV-0054, SP-C-0016, SP-RV-0056).
    private static ReviewMentionDto.ReasonEnum reason(final ChangeRequestMessage message, final Set<ChangeRequestMessage> own,
            final Set<ChangeRequestMessage> requested, final Set<ChangeRequestMessage> onMyChanges) {
        if (own.contains(message)) {
            return ReviewMentionDto.ReasonEnum.OWN_REQUEST;
        }
        if (requested.contains(message)) {
            return ReviewMentionDto.ReasonEnum.REQUESTER;
        }
        return onMyChanges.contains(message) ? ReviewMentionDto.ReasonEnum.MY_CHANGE : ReviewMentionDto.ReasonEnum.MENTION;
    }

    private Optional<OpenSpecSnapshotDto> latest(final Project project, final String subject) {
        final List<OpenSpecSnapshotSummaryDto> saved = snapshots.list(project.getInternalRef(), subject);
        return saved.isEmpty() ? Optional.empty() : Optional.of(snapshots.get(project.getInternalRef(), saved.getFirst().getSourceCommitSha(), subject));
    }

    private static boolean outdated(final ChangeRequestThread thread, final List<OpenSpecSnapshotFileDto> files) {
        return files.stream().filter(file -> !file.getArchived() && file.getPath().equals(thread.getPath()))
                .flatMap(file -> (ReviewSummaries.baseline(file.getPath()) ? RequirementAnchors.parseBaseline(file) : RequirementAnchors.parse(file)).stream())
                .filter(anchor -> anchor.requirement().equals(thread.getRequirement()))
                .noneMatch(anchor -> Objects.equals(anchor.contentHash(), thread.getContentHash()));
    }

    private static String excerpt(final String body) {
        final String text = body == null ? "" : body.replaceAll("\\s+", " ").strip();
        if (text.length() <= EXCERPT_LENGTH) {
            return text;
        }
        final int end = Character.isHighSurrogate(text.charAt(EXCERPT_LENGTH - 2)) ? EXCERPT_LENGTH - 2 : EXCERPT_LENGTH - 1;
        return text.substring(0, end) + "…";
    }
}
