package com.specmorrow.review.service;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.function.Function;

import com.specmorrow.common.reference.ChangeRequestNumber;
import com.specmorrow.dto.ChangePullRequestDto;
import com.specmorrow.dto.DecisionActorDto;
import com.specmorrow.dto.OpenSpecSnapshotFileDto;
import com.specmorrow.dto.OpenSpecSnapshotSummaryDto;
import com.specmorrow.openspec.service.ChangeProposalClaimService;
import com.specmorrow.openspec.service.ChangeRequestSource;
import com.specmorrow.openspec.service.OpenSpecSnapshotQueryService;
import com.specmorrow.openspec.service.PullRequestQueryService;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.review.entity.ChangeRequestMessage;
import com.specmorrow.review.entity.ChangeRequestThread;
import com.specmorrow.review.repository.ChangeRequestMessageRepository;
import com.specmorrow.review.repository.ChangeRequestThreadRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Serves change requests to the knowledge tools of the openspec module (SP-K-0020, SP-K-0022). */
@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class ChangeRequestThreadLookup implements ChangeRequestSource {
    private static final String OPEN = "OPEN";
    private final ChangeRequestThreadRepository threads;
    private final ChangeRequestMessageRepository messages;
    private final ChangeProposalClaimService proposals;
    private final OpenSpecSnapshotQueryService snapshots;
    private final PullRequestQueryService pullRequests;
    private final ReviewActors actors;

    @Override
    public Optional<View> find(final Project project, final String subject, final int number) {
        return change(project, number).map(thread -> view(thread, subject));
    }

    @Override
    public Optional<Long> openThread(final Project project, final int number) {
        return change(project, number).filter(thread -> OPEN.equals(thread.getStatus())).map(ChangeRequestThread::getId);
    }

    @Override
    @Transactional
    public void addReply(final Project project, final String subject, final int number, final String body) {
        final ChangeRequestThread thread = change(project, number).orElseThrow(ProjectNotFoundException::new);
        messages.save(new ChangeRequestMessage(thread, "REPLY", body, null, subject, null));
    }

    // A discussion has no number, so it can never be found here.
    private Optional<ChangeRequestThread> change(final Project project, final int number) {
        return threads.findByProjectAndNumberAndDeletedAtAfter(project, number, Instant.now());
    }

    private View view(final ChangeRequestThread thread, final String subject) {
        final Function<String, DecisionActorDto> names = actors.resolver();
        final List<ChangeRequestMessage> saved = messages.findAllByThreadInAndDeletedAtAfterOrderByIdAsc(List.of(thread), Instant.now());
        final String reason = saved.stream().filter(message -> "REQUEST".equals(message.getKind())).map(ChangeRequestMessage::getBody).findFirst().orElse(null);
        final List<Message> replies = saved.stream().filter(message -> !"REQUEST".equals(message.getKind()))
                .map(message -> new Message(message.getKind(), names.apply(message.getAuthor()).getDisplayName(), message.getBody(), message.getStatus(),
                        message.getCreatedAt())).toList();
        final Optional<RequirementAnchors.Anchor> current = current(thread, subject);
        final boolean outdated = current.map(anchor -> !anchor.contentHash().equals(thread.getContentHash())).orElse(true);
        return new View(ChangeRequestNumber.format(thread.getNumber()), thread.getPath(), thread.getRequirement(), thread.getStatus(), outdated,
                thread.getQuote(), thread.getSuggestion(), reason, thread.getRequestedText(), current.map(RequirementAnchors.Anchor::content).orElse(null),
                names.apply(thread.getRequestedBy()).getDisplayName(), replies,
                proposals.pullRequestsByThread(List.of(thread.getId())).getOrDefault(thread.getId(), List.of()));
    }

    // The requirement in the thread's source as last saved: the newest snapshot of the repository, or the head of the pull request.
    // A source that cannot be read counts as the requirement being gone, so the request reads as outdated rather than failing.
    private Optional<RequirementAnchors.Anchor> current(final ChangeRequestThread thread, final String subject) {
        final String ref = thread.getProject().getInternalRef();
        try {
            final List<OpenSpecSnapshotFileDto> files = thread.getPullRequest() == null
                    ? snapshots.get(ref, newestSnapshot(ref, subject, thread.getRepositoryId()), subject).getFiles()
                    : pullRequests.revision(ref, subject, thread.getPullRequest(), headOf(ref, subject, thread), false, thread.getRepositoryId()).getFiles();
            return files.stream().filter(file -> file.getPath().equals(thread.getPath()))
                    .flatMap(file -> (ReviewSummaries.baseline(file.getPath()) ? RequirementAnchors.parseBaseline(file) : RequirementAnchors.parse(file)).stream())
                    .filter(anchor -> anchor.requirement().equals(thread.getRequirement())).findFirst();
        } catch (final ProjectNotFoundException unavailable) {
            return Optional.empty();
        }
    }

    private String newestSnapshot(final String ref, final String subject, final long repositoryId) {
        return snapshots.list(ref, subject).stream().filter(summary -> summary.getRepositoryId() != null && summary.getRepositoryId() == repositoryId)
                .map(OpenSpecSnapshotSummaryDto::getSourceCommitSha).findFirst().orElseThrow(ProjectNotFoundException::new);
    }

    private String headOf(final String ref, final String subject, final ChangeRequestThread thread) {
        return pullRequests.list(ref, subject, true).getPullRequests().stream().filter(pr -> pr.getNumber().equals(thread.getPullRequest()))
                .map(ChangePullRequestDto::getHeadSha).findFirst().orElseThrow(ProjectNotFoundException::new);
    }
}
