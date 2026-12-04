# Proposal

## Why

The navigator's Specs | Changes switch is a segmented control with "Specs · 103" text. The agreed design shows them as underlined tabs with an icon and a count badge, so the two modes read as places to browse rather than a setting.

## What Changes

- The navigator shows Specs and Changes as stretched tabs at its top: a document icon for Specs and a document with plus and minus for Changes, each with its label and a count badge (specs in the baseline, open changes). The selected tab is underlined and tinted in the brand colour.
- The navigator content below is the tab panel of the selected tab.
- The shared tabs component accepts an optional `icon` (`specs` or `changes`) and `count` per tab.
- Behaviour stays the same: Specs opens the project overview, Changes the changes view; the archive view keeps Changes selected.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `workspace-navigation`: the navigator column offers Specs and Changes tabs with icons and counts.
- `frontend-design-system`: tabs can show an icon and a count.

## Impact

- Frontend only: `design-system/tabs`, `project-overview` navigator, README, reference page and tests.
