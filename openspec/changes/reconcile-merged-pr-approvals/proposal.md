## Why

A team can archive an OpenSpec change before opening its pull request. Reviewers need to review that change and see their Specmorrow approval when reading the resulting specification.

## What Changes

Discover changes in either layout and show applicable PR approvals on the merged baseline requirement.

When a later commit archives a reviewed change in the same open PR, preserve approvals on unchanged requirements through the move and subsequent merge.

## Capabilities

### Modified Capabilities

- openspec — discover active and archived change directories touched by a PR.
- review — display approvals with their PR provenance on merged specifications.

## Impact

Extends discover-github-change-prs and the baseline review read model.
