---
sidebar_label: Spec knowledge
---

# spec-knowledge Specification

## Purpose

Lets people and their AI clients explore a project's synced baseline specifications and check a proposed change for conflicts, through access-controlled, size-bounded tools.

## Requirements

### Requirement: `SP-K-0001` Each saved baseline is indexed by requirement

When the system saves a project's baseline snapshot, it SHALL index every requirement in the snapshot's current specifications. Each entry SHALL hold the capability path, the requirement ID (if the heading starts with a code-formatted ID), title, requirement text, scenarios and content hash. Headings inside fenced code SHALL be ignored. A snapshot SHALL become queryable only once its index is complete.

#### Scenario: Requirements with and without IDs are indexed
- **WHEN** a baseline is saved containing `### Requirement: \`RI-EX-0001\` Exposure is answerable as at a date` and a requirement heading without an ID
- **THEN** the first is indexed with ID `RI-EX-0001` and its title, and the second is indexed by capability and title with no ID

#### Scenario: Fenced examples are not requirements
- **WHEN** a spec contains a `### Requirement:` line inside a fenced code block
- **THEN** no index entry is created for that line

#### Scenario: Failed indexing does not replace the queryable baseline
- **WHEN** indexing a newly saved snapshot fails
- **THEN** tools continue to answer from the previous fully indexed baseline and report its source commit

### Requirement: `SP-K-0002` Requirement references form a navigable graph

The index SHALL record a directed reference from one baseline requirement to another whenever its text or scenarios mention the other's ID. Self-mentions and IDs not defined in the same baseline SHALL NOT create references.

#### Scenario: A cross-capability mention creates a reference
- **WHEN** a requirement in `mem/policy` mentions `SE-AC-0004`, defined in another capability of the same baseline
- **THEN** a reference from that requirement to `SE-AC-0004` exists and is traversable in both directions

#### Scenario: Unknown IDs are not linked
- **WHEN** a requirement mentions an ID that no requirement in the baseline defines
- **THEN** no reference is created for that mention

### Requirement: `SP-K-0003` Knowledge tools answer from the latest indexed baseline of an accessible project

Every knowledge tool except the project list SHALL take a project reference and SHALL answer only from that project's latest fully indexed baseline. Each response SHALL include the baseline's source commit. Access SHALL follow the project's existing rules. An inaccessible or missing project SHALL produce the same non-disclosing error.

#### Scenario: A member queries their project
- **WHEN** a project member calls a knowledge tool for their project
- **THEN** the response contains results from the latest indexed baseline and that baseline's source commit

#### Scenario: A non-member is not told the project exists
- **WHEN** a caller who cannot access a project calls a knowledge tool with its reference
- **THEN** the error is identical to the one for a project reference that does not exist

#### Scenario: Project without an indexed baseline
- **WHEN** a member calls a knowledge tool for a project that has no indexed baseline yet
- **THEN** the tool reports that no baseline is available instead of returning empty results as if the baseline were empty

### Requirement: `SP-K-0004` External reviewers receive requirement text without scenarios

For a caller who holds only the external reviewer role, every knowledge tool response SHALL omit scenario content while keeping requirement IDs, titles and requirement text.

#### Scenario: External reviewer reads a requirement
- **WHEN** an external reviewer with project access requests a requirement that has scenarios
- **THEN** the response contains its ID, title and requirement text, and contains no scenario content

### Requirement: `SP-K-0018` The project list shows which projects a caller can ask about

The project list tool SHALL take no project reference and SHALL return every project the caller can access under the existing project access rules, each with its reference, name, whether the caller is a member, and its latest indexed baseline's source commit or a note that none exists. It SHALL NOT return a project the caller cannot access. The list SHALL be in name order.

#### Scenario: A member lists their projects
- **WHEN** a member who has joined two projects calls the project list
- **THEN** exactly those two are returned in name order, each marked as joined and with its baseline commit

#### Scenario: A project without an indexed baseline is still listed
- **WHEN** a member's project has no indexed baseline yet
- **THEN** it is listed with a note that no baseline is available

#### Scenario: An administrator sees every project
- **WHEN** an administrator who has joined none of the projects calls the project list
- **THEN** every non-deleted project is returned, each marked as not joined

#### Scenario: Inaccessible projects are not revealed
- **WHEN** a caller with access to one project calls the project list while other projects exist
- **THEN** only the accessible project is returned and nothing indicates that others exist

### Requirement: `SP-K-0005` The capability catalogue lists every capability compactly

The catalogue tool SHALL list every capability in the baseline with its path, sidebar label (if present), purpose summary and requirement count. The list SHALL be in path order.

#### Scenario: Catalogue of a large baseline
- **WHEN** a member requests the catalogue of a baseline with 103 capabilities
- **THEN** all 103 appear in path order, each with path, purpose summary and requirement count

### Requirement: `SP-K-0006` Requirements are searchable by text and ID

The search tool SHALL return baseline requirements that match the query text, in relevance order. An exact requirement ID SHALL rank first. Callers MAY narrow by capability path prefix. Results SHALL hold ID, capability, title and requirement text, but not scenarios. The result count SHALL default to 10 and SHALL be capped at 25.

#### Scenario: Search by words
- **WHEN** a member searches for "benefit accumulation" with no limit
- **THEN** at most 10 matching requirements are returned in relevance order without scenarios

#### Scenario: Search by exact ID
- **WHEN** a member searches for `RI-EX-0002`
- **THEN** the requirement with that ID is the first result

#### Scenario: Narrow by domain
- **WHEN** a member searches with capability prefix `mem/`
- **THEN** only requirements whose capability path starts with `mem/` are returned

### Requirement: `SP-K-0007` Requirements and specs can be read in full

The system SHALL return one or more requirements by ID, or by capability and title, with full text and scenarios. It SHALL return a capability's purpose and its requirements in document order, from a caller-supplied position. Requested items not found SHALL be reported individually instead of failing the whole request.

#### Scenario: Read several requirements, one unknown
- **WHEN** a member requests `RI-EX-0001` and an ID that does not exist
- **THEN** the response contains the full first requirement and reports the second as not found

#### Scenario: Read a capability in parts
- **WHEN** a member reads a capability whose requirements exceed one response
- **THEN** the response contains the purpose, the leading requirements in document order, and the position to continue from

### Requirement: `SP-K-0008` Related requirements can be explored without unbounded growth

The related tool SHALL return requirements linked to a given one in either direction, up to depth 2. Requirements at depth 1 SHALL include requirement text. Requirements beyond depth 1 SHALL include only ID, capability, title and distance. Depth above 2 SHALL be rejected as invalid.

#### Scenario: Depth-2 neighbourhood of a hub requirement
- **WHEN** a member requests depth 2 around a requirement with 24 direct references
- **THEN** the 24 direct neighbours include requirement text and the further neighbours include only ID, capability, title and distance

#### Scenario: Depth too large
- **WHEN** a member requests depth 3
- **THEN** the request is rejected as invalid and nothing is returned

### Requirement: `SP-K-0009` Open changes report the requirements they touch

The open-changes tool SHALL list the project's open change PRs from the latest discovery. For each change it SHALL list the requirements it adds, modifies, removes or renames, by capability and ID (or title). Callers MAY filter to changes touching one requirement. A PR whose content has not been imported SHALL be listed as not yet analysable, not left out.

#### Scenario: Filter by requirement
- **WHEN** two open PRs modify `RI-EX-0001` and a third does not, and a member filters by `RI-EX-0001`
- **THEN** only the two PRs are returned, each with its number, title and operation on that requirement

#### Scenario: PR content not imported yet
- **WHEN** an open PR has been discovered but its change content has not been imported
- **THEN** it is listed and marked as not yet analysable

### Requirement: `SP-K-0010` A proposed change is checked for structural conflicts

The conflict check SHALL accept an open change PR number or draft delta specs (capability path plus delta markdown). It SHALL return findings with kind, requirements involved and evidence. Kinds: `UNKNOWN_TARGET`, `ALREADY_EXISTS`, `DUPLICATE_ID`, `CONCURRENT_CHANGE`, `DANGLING_REFERENCE`, `UNADDRESSED_DEPENDENT`. The same input SHALL always give the same findings.

#### Scenario: Modify a requirement that does not exist
- **WHEN** a draft delta modifies a requirement whose ID is not defined in that capability of the baseline
- **THEN** an `UNKNOWN_TARGET` finding names the requirement and capability

#### Scenario: Two open changes modify the same requirement
- **WHEN** the checked PR and another open PR both modify `RI-EX-0001`
- **THEN** a `CONCURRENT_CHANGE` finding names `RI-EX-0001` and the other PR's number and title

#### Scenario: A dependent requirement is not addressed
- **WHEN** a draft removes `SE-AC-0004` and baseline requirement `MEM-PO-0010` references it but is not in the draft
- **THEN** an `UNADDRESSED_DEPENDENT` finding names `MEM-PO-0010` and `SE-AC-0004`

#### Scenario: Clean change
- **WHEN** a draft adds a requirement with a new ID and mentions only existing IDs
- **THEN** the check returns no findings and reports the baseline commit it checked against

#### Scenario: Oversized draft
- **WHEN** a draft larger than 256 KB is submitted
- **THEN** the check is rejected as invalid without partial findings

### Requirement: `SP-K-0011` Tool responses are size-bounded and say when they are partial

Each knowledge tool response SHALL stay within a fixed size limit. When results are cut to fit, the response SHALL say so and SHALL state how to fetch the rest. Results SHALL never be silently dropped.

#### Scenario: Large capability read
- **WHEN** a member reads the largest capability, whose full content exceeds the response limit
- **THEN** the response stays within the limit, is marked partial, and gives the position to continue from

### Requirement: `SP-K-0012` Knowledge tools are available to AI clients over authenticated MCP

The system SHALL expose the knowledge tools as Model Context Protocol tools over HTTP. Callers SHALL present a valid identity-provider token, and the system SHALL publish OAuth protected-resource metadata that names the identity provider. Every tool except the change proposal tool SHALL be read-only. No tool SHALL call a language model.

#### Scenario: Client discovers how to authenticate
- **WHEN** an MCP client calls the endpoint without a token
- **THEN** the response is unauthorized and points to protected-resource metadata naming the identity provider

#### Scenario: Authenticated client lists tools
- **WHEN** an MCP client with a valid token lists tools
- **THEN** it receives the project list, catalogue, search, read, related, open-changes, conflict-check and change-proposal tools with their input schemas

### Requirement: `SP-K-0013` An agreed draft becomes a change pull request

The change proposal tool SHALL open one pull request that adds the drafted change files under `openspec/changes/<name>/`, against the default branch. It SHALL NOT merge, its title and the commit message SHALL follow Conventional Commits (`docs(openspec): propose change <name>`), and its description SHALL name the requester by display name only. It SHALL create nothing when the conflict check finds an unknown target, an existing requirement being added, a duplicate ID or a dangling reference. Other findings SHALL be listed in the description.

#### Scenario: A clear draft opens a pull request
- **WHEN** a member proposes a change named `add-cover-limits` with a proposal and one delta spec that raises no blocking finding
- **THEN** a pull request titled `docs(openspec): propose change add-cover-limits`, adding exactly those files under `openspec/changes/add-cover-limits/`, is opened against the default branch, and the response gives its number and link

#### Scenario: Blocking finding stops the proposal
- **WHEN** a member proposes a delta that modifies a requirement the baseline does not define
- **THEN** no pull request is created and the response lists the finding

#### Scenario: Advisory findings travel with the pull request
- **WHEN** a member proposes a change that another open pull request also modifies
- **THEN** the pull request is opened and its description names the other pull request

#### Scenario: The change name is already in use
- **WHEN** the repository already has a change folder, or an open proposal branch, with the requested name and different content
- **THEN** the request is rejected, names the existing pull request when there is one, and creates nothing

#### Scenario: Repeating a proposal does not duplicate it
- **WHEN** a member sends the same project, name and content again after the pull request was opened
- **THEN** the response returns the pull request that already exists and no second one is opened

#### Scenario: The pull request appears in Specmorrow
- **WHEN** the next discovery of open change pull requests runs after a proposal
- **THEN** the pull request is listed as an open change of the project

### Requirement: `SP-K-0017` Proposed files are limited to one change folder

The change name SHALL be lowercase words joined by hyphens. The files SHALL be `proposal.md`, optionally `design.md` and `tasks.md`, and at least one `specs/<capability>/spec.md`. Any other path SHALL be rejected, and so SHALL a total size above 256 KB.

#### Scenario: Files outside the change folder are refused
- **WHEN** a member proposes a file whose path leaves `openspec/changes/<name>/`
- **THEN** the request is rejected as invalid and nothing is created in the repository

#### Scenario: Oversized proposal is refused
- **WHEN** a member proposes files whose total size is above 256 KB
- **THEN** the request is rejected as invalid and nothing is created in the repository

### Requirement: `SP-K-0014` Only project members may propose

The change proposal tool SHALL be available only to the project's owner or an active member who does not hold only the external reviewer role. An administrator who has not joined the project SHALL NOT propose. A caller who cannot access the project SHALL receive the same non-disclosing error as for the knowledge tools. A caller who can access the project but may not propose SHALL be told so and nothing SHALL be created.

#### Scenario: External reviewer cannot propose
- **WHEN** a caller who holds only the external reviewer role proposes a change for a project they can access
- **THEN** the request is refused as not permitted and nothing is created

#### Scenario: Administrator who has not joined cannot propose
- **WHEN** an administrator who is not the owner or a member of a project proposes a change for it
- **THEN** the request is refused as not permitted and nothing is created

#### Scenario: Non-member is not told the project exists
- **WHEN** a caller who cannot access a project proposes a change for it
- **THEN** the error is identical to the one for a project reference that does not exist

### Requirement: `SP-K-0015` The assistant is guided to clarify before proposing

The system SHALL offer an MCP prompt that instructs the assistant to interview the requester until the purpose, scope, affected requirements and open questions are settled, to check the draft for conflicts, to show the requester the files and findings, and to propose only after the requester confirms. The prompt SHALL state that drafts must contain specification text only and no restricted data.

#### Scenario: Client lists the guided prompt
- **WHEN** an authenticated MCP client lists prompts
- **THEN** the change proposal prompt is listed with a description of what it guides

#### Scenario: The prompt requires confirmation
- **WHEN** a client fetches the change proposal prompt
- **THEN** its text tells the assistant to ask for confirmation before calling the change proposal tool

### Requirement: `SP-K-0016` A failed proposal leaves no half-made change

When opening the pull request fails after the branch exists, the system SHALL remove the branch it created and SHALL report the failure so the member can try again. A refusal by GitHub for a missing permission SHALL be reported as a configuration problem, not as a problem with the draft.

#### Scenario: Pull request creation fails
- **WHEN** the branch and commit are made but GitHub refuses to open the pull request
- **THEN** the branch is deleted, no pull request exists, and the response says the proposal can be sent again

#### Scenario: The App lacks write permission
- **WHEN** the project's GitHub App installation has not accepted the write permissions
- **THEN** the response says the repository connection is not set up for proposals, and nothing is created

### Requirement: `SP-K-0019` The GitHub App does not approve a pull request it opened

GitHub does not let an author approve its own pull request. The system SHALL therefore NOT attempt the GitHub approval of `SP-RV-0057` for a pull request that it opened for a proposal. The approval outcome of such a pull request SHALL be reported as not attempted, never as refused. Decisions on its requirements SHALL be saved and shown as for any other pull request.

#### Scenario: A fully approved proposal gets no App approval
- **WHEN** every requirement of a pull request that Specmorrow opened for a proposal is approved
- **THEN** no GitHub review is submitted, the approval outcome is not attempted, and the page does not say that GitHub refused the approval

#### Scenario: Other pull requests are unchanged
- **WHEN** every requirement of a pull request that a person opened is approved
- **THEN** the approval of `SP-RV-0057` is submitted as before

### Requirement: `SP-K-0024` The proposal's questions and answers are posted on the change request

The change proposal tool MAY take the questions the assistant asked the requester and the answers it got, at most 20, each side at most 2000 characters. When the proposal answers a change request, the system SHALL post them as one reply by the calling member on that change request before it opens the pull request. Without a change request they SHALL be dropped. A pair without a question or an answer SHALL be rejected before anything is claimed or sent.

#### Scenario: Questions and answers reach the change request

- **WHEN** a member proposes a change for `CR-0001` with one question and its answer
- **THEN** a reply holding that question and answer is on `CR-0001`, posted by that member, before the pull request opens

#### Scenario: No change request

- **WHEN** a member proposes a change without a change request but with questions and answers
- **THEN** the pull request opens and no reply is posted

#### Scenario: A pair has no answer

- **WHEN** a clarification has a blank answer
- **THEN** the request is rejected and nothing is claimed or sent
