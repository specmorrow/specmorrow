## Why

When a change touches several requirements, its requirement list shows each one as a row with the same badge, a muted ID and a thin divider. Rows with the same operation, typically several "Modified" rows, read as one block, and on the requirement page the reviewer only sees the position within one delta spec, so moving to the next requirement across specs is not obvious.

## What Changes

- Each row in a change's requirement list gets a coloured leading edge for its operation (added, modified, removed, renamed), and its requirement ID and operation move into a leading column. Spec group headings become a filled band naming the spec and its requirement count.
- A change requirement's page shows the change and the spec in its navigation, its position across the whole change ("2 of 5"), a strip with one segment per requirement of the change marking the current one, and previous/next controls that step across specs.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `review`: adds `SP-RV-0060`, a change's requirement list separates its requirements; modifies `SP-RV-0043` so a change requirement's page shows its position across the change and steps through it.

## Impact

- Frontend only: `project-overview` (change list template and `requirementPage`), `requirement-page` (navigation for change requirements), `review-columns.css`, `requirement-page.css`.
- No API, persistence or design-system component change.
- Tests: `project-overview.spec.ts` and `requirement-page.spec.ts`.
