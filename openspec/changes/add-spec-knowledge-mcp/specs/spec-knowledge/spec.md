## Purpose

Lets people and their AI clients explore a project's synced baseline specifications and check a proposed change for conflicts, through access-controlled, size-bounded tools.

## ADDED Requirements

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

Every knowledge tool SHALL take a project reference and SHALL answer only from that project's latest fully indexed baseline. Each response SHALL include the baseline's source commit. Access SHALL follow the project's existing rules. An inaccessible or missing project SHALL produce the same non-disclosing error.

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

The system SHALL expose the knowledge tools as Model Context Protocol tools over HTTP. Callers SHALL present a valid identity-provider token, and the system SHALL publish OAuth protected-resource metadata that names the identity provider. The tools SHALL be read-only and SHALL NOT call any language model.

#### Scenario: Client discovers how to authenticate
- **WHEN** an MCP client calls the endpoint without a token
- **THEN** the response is unauthorized and points to protected-resource metadata naming the identity provider

#### Scenario: Authenticated client lists tools
- **WHEN** an MCP client with a valid token lists tools
- **THEN** it receives the catalogue, search, read, related, open-changes and conflict-check tools with their input schemas
