## MODIFIED Requirements

### Requirement: The workspace has a navigator column

Outside a project, projects SHALL appear only in the main Overview. Inside a project it SHALL offer Specs and Changes tabs at its top, each with an icon and a count badge (the specs in the baseline and the open changes), the selected tab underlined: Specs lists the baseline specs grouped by domain with requirement counts and marks the open spec; Changes lists the open changes with review state and decided count, then the archived changes grouped by date, newest first. A footer fixed to its bottom SHALL hold Analytics and Settings. Below 1100px wide it SHALL open from a Browse button as a sheet.

#### Scenario: Browse projects
- **WHEN** a member opens the workspace Overview without a selected project
- **THEN** accessible projects appear in the main content only and the navigator retains its Analytics and Settings footer

#### Scenario: Browse specs
- **WHEN** a member opens a project with specs in the adm and bil domains, which declare the names System Admin and Billing
- **THEN** the navigator shows System Admin and Billing with their requirement counts, and selecting Billing's Premium Calculation opens that spec and marks it

#### Scenario: Browse changes
- **WHEN** a member switches the navigator to Changes in a project with four open and 89 archived changes
- **THEN** the four open changes are listed with their review state, followed by the archived changes grouped by date with the newest date open

#### Scenario: Reach a workspace section
- **WHEN** a member selects Analytics in the navigator's footer
- **THEN** the Analytics view opens at its URL

#### Scenario: Switch with tabs
- **WHEN** a member views the navigator of a project with 103 baseline specs and 4 open changes
- **THEN** it shows a Specs tab with count 103 and a Changes tab with count 4, the selected one marked with `aria-selected`, and choosing Changes opens the changes view
