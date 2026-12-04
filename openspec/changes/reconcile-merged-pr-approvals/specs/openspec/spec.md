---
sidebar_label: OpenSpec
---

## ADDED Requirements

### Requirement: `SP-O-0009` Discover active and archived PR changes

The system SHALL discover and expose for review each change touched by an open PR under either active or archived change roots.

#### Scenario: PR opened with an active change
- **WHEN** discovery imports a PR adding openspec/changes/example
- **THEN** the active change appears for review at its saved PR head

#### Scenario: PR opened with an archived change
- **WHEN** a PR adds or moves a change to openspec/changes/archive/2026-12-02-example
- **THEN** discovery exposes the archived destination once for review at its saved PR head
