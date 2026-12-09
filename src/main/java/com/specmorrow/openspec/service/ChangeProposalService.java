package com.specmorrow.openspec.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

import com.specmorrow.account.AccountDirectory;
import com.specmorrow.common.reference.ChangeRequestNumber;
import com.specmorrow.infra.configuration.github.GitHubChangeProposalWriteService;
import com.specmorrow.infra.configuration.github.GitHubClientException;
import com.specmorrow.openspec.entity.GitHubRepositoryBinding;
import com.specmorrow.openspec.exception.ChangeProposalException;
import com.specmorrow.openspec.exception.InvalidKnowledgeRequestException;
import com.specmorrow.openspec.repository.GitHubRepositoryBindingRepository;
import com.specmorrow.project.entity.Project;
import com.specmorrow.project.exception.ProjectNotFoundException;
import com.specmorrow.project.service.ProjectAccessService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/**
 * Turns an agreed draft into a change pull request in the project's repository (SP-K-0013 to SP-K-0017, SP-K-0022, design D9,
 * ADR sp-041). It holds no transaction while GitHub is called; the claim row makes a repeat return the same pull
 * request. Draft text is never stored or logged.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ChangeProposalService {
    static final Pattern NAME = Pattern.compile("[a-z0-9-]+");
    static final int MAX_NAME = 64;
    static final int MAX_CLARIFICATIONS = 20;
    static final int MAX_CLARIFICATION_CHARS = 2000;
    private static final Pattern CAPABILITY_SEGMENT = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_-]*");
    private static final int MAX_CAPABILITY_DEPTH = 4;
    private static final Set<String> TOP_LEVEL = Set.of("proposal.md", "design.md", "tasks.md");

    private final ProjectAccessService access;
    private final ConflictCheckService conflicts;
    private final GitHubRepositoryBindingRepository bindings;
    private final ChangeProposalClaimService claims;
    private final GitHubChangeProposalWriteService github;
    private final AccountDirectory accounts;
    private final ChangeRequestSource changeRequests;

    /** One proposed file: a path inside the change folder and its text. */
    public record ProposedFile(String path, String content) { }

    /** One question the assistant asked the requester and the answer it got. */
    public record Clarification(String question, String answer) { }

    public enum Status { OPENED, EXISTING, BLOCKED }

    /** {@code findings} are the blocking ones when BLOCKED and the advisory ones otherwise. */
    public record Result(Status status, Long pullRequest, String url, List<ConflictCheckService.Finding> findings) { }

    /** {@code changeRequest} is the number of the change request this answers, or null (SP-K-0022). */
    public Result propose(final String ref, final String subject, final boolean externalReviewerOnly, final String name,
            final List<ProposedFile> files, final String changeRequest) {
        return propose(ref, subject, externalReviewerOnly, name, files, changeRequest, null);
    }

    /** {@code clarifications} are posted as a reply on the change request before the pull request opens, and dropped when there is none (SP-K-0024). */
    public Result propose(final String ref, final String subject, final boolean externalReviewerOnly, final String name,
            final List<ProposedFile> files, final String changeRequest, final List<Clarification> clarifications) {
        final Project project = access.requireAccess(ref, subject);
        if (externalReviewerOnly || !access.isMember(project, subject)) {
            throw new ChangeProposalException(HttpStatus.FORBIDDEN,
                    "Only the owner or a member of the project can propose a change, and not as an external reviewer");
        }
        final Map<String, String> valid = validate(name, files);
        final String discussion = discussion(clarifications);
        // Resolved before anything is claimed or sent, so an unusable change request creates nothing; it looks like any other unknown project.
        final Integer number = changeRequest == null ? null : ChangeRequestNumber.parse(changeRequest).orElseThrow(ProjectNotFoundException::new);
        final Long thread = number == null ? null : changeRequests.openThread(project, number).orElseThrow(ProjectNotFoundException::new);
        final List<ConflictCheckService.Draft> drafts = valid.entrySet().stream()
                .filter(entry -> entry.getKey().startsWith("specs/"))
                .map(entry -> new ConflictCheckService.Draft(capability(entry.getKey()), entry.getValue()))
                .toList();
        final ConflictCheckService.Result check = conflicts.checkDraft(ref, subject, drafts);
        if (check.blocked()) {
            return new Result(Status.BLOCKED, null, null, check.findings().stream().filter(finding -> finding.kind().blocking()).toList());
        }
        final GitHubRepositoryBinding binding = bindings.findByProjectAndDeletedAtAfter(project, Instant.now())
                .orElseThrow(() -> new ChangeProposalException(HttpStatus.CONFLICT, "The project has no connected repository"));
        final ChangeProposalClaimService.Claim claim = claims.claim(project.getId(), binding.getRepositoryId(), name, hash(valid, number), subject, thread);
        switch (claim.status()) {
            case EXISTING -> {
                return new Result(Status.EXISTING, claim.pullRequest(), url(binding, claim.pullRequest()), List.of());
            }
            case IN_PROGRESS -> throw new ChangeProposalException(HttpStatus.CONFLICT,
                    "This proposal is already being sent; try again in a moment");
            case NAME_IN_USE -> throw nameInUse(name, claim.pullRequest());
            default -> { }
        }
        final List<ConflictCheckService.Finding> advisory = check.findings();
        if (number != null && discussion != null) {
            changeRequests.addReply(project, subject, number, discussion);
        }
        final GitHubChangeProposalWriteService.Result written;
        try {
            written = github.open(new GitHubChangeProposalWriteService.Request(binding.getAppId(), binding.getInstallationId(),
                    binding.getOwner(), binding.getRepository(), binding.getDefaultBranch(), name, valid,
                    "docs(openspec): propose change " + name, body(name, requester(subject), valid.keySet(), advisory, number)));
        } catch (final RuntimeException failure) {
            claims.release(claim.claim());
            log.warn("Opening the change proposal {} failed: {}", name, failure instanceof GitHubClientException refused
                    ? "GitHub answered " + refused.statusCode() : failure.getClass().getSimpleName());
            throw new ChangeProposalException(HttpStatus.BAD_GATEWAY,
                    "The pull request could not be opened and nothing was left behind; send the proposal again");
        }
        switch (written.status()) {
            case NOT_PERMITTED -> {
                claims.release(claim.claim());
                throw new ChangeProposalException(HttpStatus.CONFLICT,
                        "The repository connection is not set up for proposals: the GitHub App needs Contents and Pull requests write permission");
            }
            case NAME_IN_USE -> {
                claims.release(claim.claim());
                throw nameInUse(name, null);
            }
            default -> { }
        }
        claims.opened(claim.claim(), written.number());
        return new Result(Status.OPENED, written.number(), written.url(), advisory);
    }

    /** The questions and answers as one reply, or null when there are none (SP-K-0024). */
    static String discussion(final List<Clarification> clarifications) {
        if (clarifications == null || clarifications.isEmpty()) {
            return null;
        }
        if (clarifications.size() > MAX_CLARIFICATIONS) {
            throw new InvalidKnowledgeRequestException("give at most " + MAX_CLARIFICATIONS + " clarifications");
        }
        final StringBuilder reply = new StringBuilder("Questions and answers from preparing the proposal:");
        for (final Clarification item : clarifications) {
            if (item == null || item.question() == null || item.question().isBlank() || item.answer() == null || item.answer().isBlank()
                    || item.question().length() > MAX_CLARIFICATION_CHARS || item.answer().length() > MAX_CLARIFICATION_CHARS) {
                throw new InvalidKnowledgeRequestException("each clarification needs a question and an answer of at most " + MAX_CLARIFICATION_CHARS + " characters");
            }
            reply.append("\n\nQ: ").append(item.question().strip()).append("\nA: ").append(item.answer().strip());
        }
        return reply.toString();
    }

    /** Validates the name and files and returns the files by path in path order (SP-K-0017). */
    static Map<String, String> validate(final String name, final List<ProposedFile> files) {
        if (name == null || name.length() > MAX_NAME || !NAME.matcher(name).matches()
                || name.startsWith("-") || name.endsWith("-") || name.contains("--")) {
            throw new InvalidKnowledgeRequestException("the change name must be lowercase words joined by hyphens, at most " + MAX_NAME + " characters");
        }
        if (files == null || files.isEmpty()) {
            throw new InvalidKnowledgeRequestException("give proposal.md and at least one delta spec");
        }
        final Map<String, String> byPath = new TreeMap<>();
        long bytes = 0;
        for (final ProposedFile file : files) {
            if (file == null || !acceptedPath(file.path()) || file.content() == null) {
                throw new InvalidKnowledgeRequestException("a file path is not allowed: use proposal.md, design.md, tasks.md or specs/<capability>/spec.md");
            }
            if (byPath.put(file.path(), file.content()) != null) {
                throw new InvalidKnowledgeRequestException("a file path is given more than once");
            }
            bytes += file.content().getBytes(StandardCharsets.UTF_8).length;
        }
        if (bytes > ConflictCheckService.MAX_DRAFT_BYTES) {
            throw new InvalidKnowledgeRequestException("the files are larger than " + ConflictCheckService.MAX_DRAFT_BYTES / 1024 + " KB");
        }
        if (!byPath.containsKey("proposal.md") || byPath.keySet().stream().noneMatch(path -> path.startsWith("specs/"))) {
            throw new InvalidKnowledgeRequestException("give proposal.md and at least one delta spec");
        }
        return new LinkedHashMap<>(byPath);
    }

    /** True only for the four allowed shapes; a path that passes cannot leave the change folder. */
    static boolean acceptedPath(final String path) {
        if (path == null) {
            return false;
        }
        if (TOP_LEVEL.contains(path)) {
            return true;
        }
        if (!path.startsWith("specs/") || !path.endsWith("/spec.md") || path.length() <= "specs//spec.md".length()) {
            return false;
        }
        final String capability = capability(path);
        final String[] segments = capability.split("/", -1);
        if (segments.length > MAX_CAPABILITY_DEPTH) {
            return false;
        }
        for (final String segment : segments) {
            if (!CAPABILITY_SEGMENT.matcher(segment).matches()) {
                return false;
            }
        }
        return true;
    }

    private static String capability(final String path) {
        return path.substring("specs/".length(), path.length() - "/spec.md".length());
    }

    // The number joins the hash only when given, so proposals made without one keep the hash they were claimed under.
    private static String hash(final Map<String, String> files, final Integer changeRequest) {
        try {
            final MessageDigest digest = MessageDigest.getInstance("SHA-256");
            files.forEach((path, content) -> {
                digest.update(path.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
                digest.update(content.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
            });
            if (changeRequest != null) {
                digest.update(("change-request:" + changeRequest).getBytes(StandardCharsets.UTF_8));
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (final NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private String requester(final String subject) {
        try {
            final String name = accounts.nameOrSubject(subject);
            // An unresolvable account yields its subject, which must not leave Specmorrow.
            return name.equals(subject) ? "a project member" : name;
        } catch (final RuntimeException unavailable) {
            return "a project member";
        }
    }

    private static String body(final String name, final String requester, final Set<String> paths,
            final List<ConflictCheckService.Finding> advisory, final Integer changeRequest) {
        final StringBuilder body = new StringBuilder("Proposed in Specmorrow by ").append(requester).append(".\n\n");
        if (changeRequest != null) {
            body.append("Answers change request ").append(ChangeRequestNumber.format(changeRequest)).append(".\n\n");
        }
        body
                .append("Adds the change `").append(name).append("` under `openspec/changes/").append(name).append("/`:\n");
        paths.forEach(path -> body.append("- `").append(path).append("`\n"));
        if (!advisory.isEmpty()) {
            body.append("\nReview needed, found by the conflict check:\n");
            final List<String> lines = new ArrayList<>();
            for (final ConflictCheckService.Finding finding : advisory) {
                lines.add("- " + finding.kind() + " in " + finding.capability() + ", " + finding.requirement() + ": " + finding.evidence()
                        + (finding.pullRequest() == null ? "" : " (#" + finding.pullRequest() + ")"));
            }
            body.append(String.join("\n", lines)).append('\n');
        }
        return body.toString();
    }

    // shortcut: assumes github.com, so a GitHub Enterprise host gets a wrong link on a repeat; store html_url if that is needed.
    private static String url(final GitHubRepositoryBinding binding, final long number) {
        return "https://github.com/" + binding.getOwner() + "/" + binding.getRepository() + "/pull/" + number;
    }

    private static ChangeProposalException nameInUse(final String name, final Long pullRequest) {
        return new ChangeProposalException(HttpStatus.CONFLICT, "The change name " + name + " is already in use"
                + (pullRequest == null ? "" : " by pull request #" + pullRequest) + "; choose another name");
    }
}
