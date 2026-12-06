package com.specmorrow.openspec.mcp;

import java.util.List;

import com.specmorrow.infra.configuration.security.CallerRoles;
import com.specmorrow.openspec.service.ChangeRequestQueryService;
import com.specmorrow.openspec.service.ChangeRequestSource;
import com.specmorrow.openspec.service.ConflictCheckService;
import com.specmorrow.openspec.service.OpenChangesQueryService;
import com.specmorrow.openspec.service.SpecKnowledgeQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.ai.mcp.annotation.McpTool;
import org.springframework.ai.mcp.annotation.McpTool.McpAnnotations;
import org.springframework.ai.mcp.annotation.McpToolParam;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * MCP tool adapters (design D5, ADR sp-041). Each resolves the caller's subject and roles and calls one service; the
 * services enforce project access (sp-027). Every tool here is read-only and works on spec text only.
 */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "specmorrow.mcp.enabled", havingValue = "true", matchIfMissing = true)
public class SpecKnowledgeTools {
    private static final String SPEC_TEXT_ONLY = " Works on specification text only: never send health, member, claims or other restricted data.";
    private static final String PROJECT = "Project reference, as returned by list_projects";

    private final SpecKnowledgeQueryService knowledge;
    private final OpenChangesQueryService openChanges;
    private final ConflictCheckService conflicts;
    private final ChangeRequestQueryService changeRequests;
    private final CallerRoles roles;

    @McpTool(name = "list_projects",
            description = "List the projects you can ask about, with their reference and the commit of their latest indexed baseline."
                    + " Start here to find the project reference the other tools need." + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public List<SpecKnowledgeQueryService.ProjectEntry> listProjects() {
        return knowledge.listProjects(subject(), roles.isAdministrator());
    }

    @McpTool(name = "catalogue",
            description = "List every capability of the project's baseline specifications with path, label, purpose and requirement count."
                    + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public SpecKnowledgeQueryService.Catalogue catalogue(
            @McpToolParam(description = PROJECT, required = true) final String project) {
        return knowledge.catalogue(project, subject());
    }

    @McpTool(name = "search_requirements",
            description = "Search baseline requirements by words or by exact requirement ID. Returns up to 25 matches (10 by default)"
                    + " with ID, capability, title and text, without scenarios." + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public SpecKnowledgeQueryService.SearchResult searchRequirements(
            @McpToolParam(description = PROJECT, required = true) final String project,
            @McpToolParam(description = "Words to search for, or an exact requirement ID", required = true) final String query,
            @McpToolParam(description = "Only capabilities whose path starts with this, e.g. mem/", required = false) final String capabilityPrefix,
            @McpToolParam(description = "Number of results, 1 to 25 (default 10)", required = false) final Integer limit) {
        return knowledge.search(project, subject(), query, capabilityPrefix, limit);
    }

    @McpTool(name = "get_requirement",
            description = "Read up to 20 requirements in full, with scenarios, each by ID or by capability and title."
                    + " Requirements that are not found are listed individually." + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public SpecKnowledgeQueryService.RequirementsResult getRequirement(
            @McpToolParam(description = PROJECT, required = true) final String project,
            @McpToolParam(description = "Requirements to read: each has an id, or a capability and a title", required = true)
            final List<SpecKnowledgeQueryService.RequirementRef> requirements) {
        return knowledge.getRequirements(project, subject(), requirements, roles.isExternalReviewerOnly());
    }

    @McpTool(name = "read_spec",
            description = "Read one capability: its purpose and requirements in document order. Long capabilities come in parts;"
                    + " when partial is true, call again with from set to next." + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public SpecKnowledgeQueryService.SpecResult readSpec(
            @McpToolParam(description = PROJECT, required = true) final String project,
            @McpToolParam(description = "Capability path from the catalogue, e.g. mem/policy", required = true) final String capability,
            @McpToolParam(description = "Position to continue from (default 0)", required = false) final Integer from) {
        return knowledge.readSpec(project, subject(), capability, from, roles.isExternalReviewerOnly());
    }

    @McpTool(name = "related",
            description = "Find requirements that mention, or are mentioned by, a requirement, up to depth 2."
                    + " Direct neighbours include text; further ones only ID, capability, title and distance." + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public SpecKnowledgeQueryService.RelatedResult related(
            @McpToolParam(description = PROJECT, required = true) final String project,
            @McpToolParam(description = "Requirement ID", required = true) final String id,
            @McpToolParam(description = "1 or 2 (default 1)", required = false) final Integer depth) {
        return knowledge.related(project, subject(), id, depth, roles.isExternalReviewerOnly());
    }

    @McpTool(name = "open_changes",
            description = "List the project's open change pull requests with the requirements each adds, modifies, removes or renames."
                    + " Optionally only those touching one requirement." + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public List<OpenChangesQueryService.OpenChange> openChanges(
            @McpToolParam(description = PROJECT, required = true) final String project,
            @McpToolParam(description = "Only changes touching this requirement ID or title", required = false) final String requirement) {
        return openChanges.openChanges(project, subject(), requirement);
    }

    @McpTool(name = "check_conflicts",
            description = "Check a proposed change for structural conflicts with the baseline and with other open changes."
                    + " Give either an open pull request number, or draft delta specs (capability path plus delta markdown, at most 256 KB)."
                    + " Findings: UNKNOWN_TARGET, ALREADY_EXISTS, DUPLICATE_ID, DANGLING_REFERENCE block a proposal;"
                    + " CONCURRENT_CHANGE and UNADDRESSED_DEPENDENT are advisory." + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public ConflictCheckService.Result checkConflicts(
            @McpToolParam(description = PROJECT, required = true) final String project,
            @McpToolParam(description = "Open change pull request number", required = false) final Long pullRequest,
            @McpToolParam(description = "Draft delta specs, each with a capability path and its delta markdown", required = false)
            final List<ConflictCheckService.Draft> drafts) {
        return pullRequest != null
                ? conflicts.checkPullRequest(project, subject(), pullRequest)
                : conflicts.checkDraft(project, subject(), drafts);
    }

    private static String subject() {
        final Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        return authentication.getName();
    }

    @McpTool(name = "get_change_request",
            description = "Read one change request a reviewer raised in Specmorrow, by its number such as CR-0042: the requirement it is about,"
                    + " the quoted passage, the suggested wording, the reason, the replies, who asked, its status, whether the requirement has"
                    + " changed since (outdated) and the pull requests already proposed for it. Use it to start from what the reviewer said."
                    + SPEC_TEXT_ONLY,
            annotations = @McpAnnotations(readOnlyHint = true, destructiveHint = false, idempotentHint = true))
    public ChangeRequestSource.View getChangeRequest(
            @McpToolParam(description = PROJECT, required = true) final String project,
            @McpToolParam(description = "The change request number, e.g. CR-0042", required = true) final String number) {
        return changeRequests.get(project, subject(), number, roles.isExternalReviewerOnly());
    }
}
