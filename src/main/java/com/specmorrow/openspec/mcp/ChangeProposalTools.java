package com.specmorrow.openspec.mcp;

import java.util.List;

import com.specmorrow.common.reference.ChangeRequestNumber;
import com.specmorrow.infra.configuration.security.CallerRoles;
import com.specmorrow.openspec.exception.InvalidKnowledgeRequestException;
import com.specmorrow.openspec.service.ChangeProposalService;
import io.modelcontextprotocol.spec.McpSchema.GetPromptResult;
import io.modelcontextprotocol.spec.McpSchema.PromptMessage;
import io.modelcontextprotocol.spec.McpSchema.Role;
import io.modelcontextprotocol.spec.McpSchema.TextContent;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpArg;
import org.springframework.ai.mcp.annotation.McpPrompt;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * The one write tool and its guiding prompt (SP-K-0013 to SP-K-0015, design D9, ADR sp-041). Switched off on its own by
 * {@code specmorrow.mcp.propose.enabled}.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "specmorrow.mcp.enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty(name = "specmorrow.mcp.propose.enabled", havingValue = "true", matchIfMissing = true)
public class ChangeProposalTools {
    static final String PROMPT = """
            You help a business user turn an idea into a change proposal for the project's specifications. \
            Work in this order and do not skip a step.

            1. Interview. Ask what problem the change solves and why now, what is in and out of scope, \
            which requirements it affects and which questions are still open. Ask one or two questions at a time \
            and keep asking until the purpose, scope, affected requirements and open questions are settled.
            2. Find the affected requirements with search_requirements, get_requirement, read_spec and related, \
            and look at open_changes for work that overlaps.
            3. Draft the change files: proposal.md (why, what changes, impact), optionally design.md and tasks.md, \
            and one delta spec per capability at specs/<capability>/spec.md with ADDED, MODIFIED, REMOVED or RENAMED \
            requirement sections.
            4. Run check_conflicts on the draft delta specs. Fix every blocking finding \
            (UNKNOWN_TARGET, ALREADY_EXISTS, DUPLICATE_ID, DANGLING_REFERENCE) and tell the user about the advisory ones.
            5. Show the user the change name, every file and the findings, and ask for explicit confirmation \
            to send it. Call propose_change only after the user has confirmed in this conversation. \
            Never call it on your own initiative.

            The files must contain specification text only: never put health, member, claims or other restricted \
            data, credentials or personal details in them. The result is a pull request that people review on GitHub; \
            tell the user its number and link.""";

    private final ChangeProposalService proposals;
    private final CallerRoles roles;

    @McpTool(name = "propose_change",
            description = "Open a pull request that adds a drafted change under openspec/changes/<name>/ of the project's repository."
                    + " Only the project's owner or a member may use it. Call it only after the user has confirmed the files and"
                    + " the conflict check findings. Files: proposal.md (required), design.md, tasks.md and one or more"
                    + " specs/<capability>/spec.md, at most 256 KB in all. Blocking findings stop the proposal; advisory ones go"
                    + " into the pull request description. Sending the same files again returns the same pull request."
                    + " When the proposal answers a change request, pass its number so the pull request names it and the request lists the pull request,"
                    + " and pass the questions you asked and the answers you got as clarifications so they appear in the discussion on that request."
                    + " Specification text only: never send health, member, claims or other restricted data.",
            annotations = @McpAnnotations(readOnlyHint = false, destructiveHint = false, idempotentHint = true, openWorldHint = true))
    public ChangeProposalService.Result proposeChange(
            @McpToolParam(description = "Project reference, as returned by list_projects", required = true) final String project,
            @McpToolParam(description = "Change name: lowercase words joined by hyphens, at most 64 characters, e.g. add-cover-limits", required = true)
            final String name,
            @McpToolParam(description = "The files: each has a path inside the change folder and its text", required = true)
            final List<ChangeProposalService.ProposedFile> files,
            @McpToolParam(description = "Number of the change request this proposal answers, e.g. CR-0042; omit when there is none", required = false)
            final String changeRequest,
            @McpToolParam(description = "The questions you asked the user and their answers, to post as a reply on the change request before the pull request opens;"
                    + " ignored when there is no change request. At most 20, each side at most 2000 characters. No restricted data.", required = false)
            final List<ChangeProposalService.Clarification> clarifications) {
        return proposals.propose(project, SecurityContextHolder.getContext().getAuthentication().getName(),
                roles.isExternalReviewerOnly(), name, files, changeRequest, clarifications);
    }

    @McpPrompt(name = "propose-change",
            description = "Guides you through describing a change, checking it against the baseline and open changes,"
                    + " and sending it as a pull request once you confirm. Give a change request number such as CR-0042"
                    + " to start from what a reviewer raised in Specmorrow.")
    public GetPromptResult proposeChangePrompt(
            @McpArg(name = "changeRequest", description = "Number of a change request to start from, e.g. CR-0042", required = false) final String changeRequest,
            @McpArg(name = "idea", description = "A first description of the change, if you have one", required = false) final String idea) {
        final StringBuilder text = new StringBuilder(PROMPT);
        if (changeRequest != null && !changeRequest.isBlank()) {
            // The prompt carries only the number: the thread is read by get_change_request, which checks the caller's access (design D6).
            final String number = ChangeRequestNumber.parse(changeRequest)
                    .stream().mapToObj(ChangeRequestNumber::format).findFirst()
                    .orElseThrow(() -> new InvalidKnowledgeRequestException(
                            "the first argument is a change request number such as CR-0042; give a description of the idea as the second argument"));
            text.append("\n\nThis change answers change request ").append(number).append(". Before you ask anything, call get_change_request with that number.")
                    .append(" Start the interview from what it holds and ask only about what is still unclear.")
                    .append(" If it is marked outdated, or its status is not OPEN, tell the user before going on.")
                    .append(" When you call propose_change, pass changeRequest ").append(number)
                    .append(" and the questions you asked and the user's answers as clarifications.");
        }
        if (idea != null && !idea.isBlank()) {
            text.append("\n\nThe user's first description of the change:\n").append(idea);
        }
        return GetPromptResult.builder(List.of(new PromptMessage(Role.USER, TextContent.builder(text.toString()).build())))
                .description("Interview, check and propose a change")
                .build();
    }
}
