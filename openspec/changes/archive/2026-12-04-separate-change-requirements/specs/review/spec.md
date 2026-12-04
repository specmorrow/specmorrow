---
sidebar_label: Review
---

## ADDED Requirements

### Requirement: `SP-RV-0060` A change's requirement list separates its requirements
The requirement list of a change SHALL show each delta requirement as a distinct row: a leading column with its requirement ID and operation label (Added, Modified, Removed or Renamed), and a leading edge in the operation's colour, with renamed using a neutral colour. The operation SHALL always be given as text, so colour is never the only signal. Requirements SHALL be grouped under a band per delta spec that names the spec and says how many requirements it holds.

#### Scenario: Rows show their ID and operation
- **WHEN** a member opens a change that modifies `SP-RV-0015` and adds `SP-C-0014`
- **THEN** the row of `SP-RV-0015` leads with "SP-RV-0015" and "Modified" and has the modified edge
- **AND** the row of `SP-C-0014` leads with "SP-C-0014" and "Added" and has the added edge

#### Scenario: Spec bands count their requirements
- **WHEN** a change touches two requirements in the `review` spec and one in the `account` spec
- **THEN** the list shows a `review` band reading "2 requirements" and an `account` band reading "1 requirement"

## MODIFIED Requirements

### Requirement: `SP-RV-0043` Change requirements open the requirement page

Each requirement of an active or PR change SHALL open on the requirement page of `SP-RV-0037` to `SP-RV-0042`, at the delta spec's URL plus `requirement=<heading>`, keeping the PR source. The page SHALL link back to the change, name the delta spec, show the requirement's position among all requirements of the change in list order (`SP-RV-0060`) and its operation, and show the comparison of `SP-RV-0005` in place of the plain requirement text. It SHALL offer previous and next controls that open the neighbouring requirement of the change, in whichever delta spec it is, and a strip with one segment per requirement of the change that marks the current one. An archived change's requirement SHALL open the same page, read-only and with the requirement's baseline versions, when reached from a requirement page or its URL; the archived change's own requirement list stays inline.

#### Scenario: Open a change requirement

- **WHEN** a member selects a modified requirement in a change's requirement list
- **THEN** its requirement page opens with the comparison, the decision bar, its open threads and its Activity

#### Scenario: Position across the change

- **WHEN** a member opens the first requirement of the second delta spec of a change whose first delta spec has one requirement and whose second has one
- **THEN** the page names the change and the second spec, reads "2 of 2" and marks the second segment of the strip

#### Scenario: Step to the next spec

- **WHEN** a member selects next on the last requirement of the first delta spec
- **THEN** the first requirement of the next delta spec opens and the list marks it

#### Scenario: Restore a PR requirement

- **WHEN** a member reloads the requirement page URL of a PR change's requirement
- **THEN** the same PR revision and requirement page are restored

#### Scenario: Archived change stays inline

- **WHEN** a member selects a requirement in an archived change's own requirement list
- **THEN** the read-only comparison shows it inline and no requirement page opens

#### Scenario: Open an archived change from a requirement

- **WHEN** a member selects "Open archived review" on a version of a baseline requirement, or reloads that page's URL
- **THEN** the archived change's requirement page opens with the comparison, no decision controls, and the same New changes, Versions and Discussions panels
