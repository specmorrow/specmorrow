---
sidebar_label: Project
---

## ADDED Requirements

### Requirement: `SP-P-0023` An administrator designates project approvers

A caller with the `ADMIN` role SHALL be able to mark or unmark an active member of a project as an approver. Members SHALL see who is an approver. A new member SHALL NOT be an approver until marked. When this requirement is introduced, every existing active member SHALL become an approver. Callers without `ADMIN` SHALL NOT change it. A change SHALL be kept in the membership's history.

#### Scenario: Administrator marks an approver
- **WHEN** an administrator marks member Alex as an approver
- **THEN** Alex is shown as an approver and can approve requirements (`SP-RV-0066`)

#### Scenario: New member
- **WHEN** an administrator adds a member
- **THEN** the member is not an approver

#### Scenario: Owner without ADMIN
- **WHEN** the project owner, without the `ADMIN` role, tries to mark an approver
- **THEN** 403 is returned and nothing changes

#### Scenario: Existing members on introduction
- **WHEN** this requirement is deployed to a project with three active members
- **THEN** all three are approvers
