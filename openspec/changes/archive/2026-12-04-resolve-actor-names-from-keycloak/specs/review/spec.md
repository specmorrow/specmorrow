# Spec Delta

## MODIFIED Requirements

### Requirement: `SP-RV-0007` Current decisions show who decided and when
For every changed requirement with a current outcome, the change review summary SHALL return the deciding member's subject and current account name, the decision time and the reason, when given, of the latest event that determined that outcome. The name SHALL be resolved from the identity provider when read, not stored; when no account is found or the provider is unavailable, the subject SHALL be returned as the name. Pending requirements SHALL return no deciding member and time. The time SHALL be the server persistence time. The record-decision response SHALL return the same attribution.

#### Scenario: Read attribution of a current decision
- **WHEN** a member reads summaries for a change in which another member approved a requirement
- **THEN** that requirement returns APPROVED with the approving member's subject, current account name and persisted decision time

#### Scenario: Latest decision is attributed
- **WHEN** member A records CHANGES_REQUESTED and member B later records APPROVED for the same requirement content
- **THEN** the summary attributes the current APPROVED outcome to member B at B's decision time

#### Scenario: Pending requirement has no attribution
- **WHEN** a changed requirement has no decision for its current content
- **THEN** it is returned as PENDING without a deciding member or decision time

#### Scenario: Decision recorded before display names were captured
- **WHEN** a current decision event was recorded before display names were captured
- **THEN** the summary returns the deciding member's current account name, or the subject when none is found

#### Scenario: Renamed member
- **WHEN** a member who recorded a decision is later renamed in the identity provider
- **THEN** summaries and the audit trail return the new name for that decision

#### Scenario: Account without a name
- **WHEN** the deciding subject has no account in the identity provider, or the provider cannot be reached
- **THEN** the summary returns the subject as the display name and the read still succeeds

### Requirement: `SP-RV-0013` Reviewer breakdown attributes current decisions once

Analytics SHALL attribute each current nonpending outcome once to its current reviewer, keeping stable subjects distinct and grouping missing actors as Unattributed. It SHALL show outcome counts and totals in deterministically sorted, scaled bars, with text explaining current attribution rather than historical performance. Subjects SHALL NOT appear in URLs or logs.

#### Scenario: Replace a decision actor
- **WHEN** a current outcome from one reviewer replaces another reviewer's earlier outcome
- **THEN** the requirement counts once under the current reviewer and the earlier event adds no credit

#### Scenario: Display duplicate names and missing actors
- **WHEN** two subjects share a display name and another nonpending instance has no actor metadata
- **THEN** the two actors have separate rows and the missing actor contributes to Unattributed, with pending instances excluded
- **AND** actors are grouped by stable subject and use their current account name; rows sort by total descending with deterministic name/key ties, and bars scale against the largest total with a safe denominator for empty data

#### Scenario: No reviewer activity
- **WHEN** all included requirements are pending or the source set is empty
- **THEN** an explicit no-decisions message appears without empty or invalid numerical bars
