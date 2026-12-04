# Proposal

## Why

Inside a project its name shows three times: next to the logo in the top bar, at the top of the navigator, and in the page heading. The two extra copies add noise. Members reviewing long specs also want more room for the content, so the navigator should fold away.

## What Changes

- The top bar no longer shows the open project's name or the `/` separator, and the navigator no longer shows it above the Specs and Changes tabs; the page heading keeps the name.
- Selecting the logo collapses the navigator to a 56px icon rail and expands it again; the choice is remembered in the browser. Inside a project the rail shows Specs and Changes as icon buttons with counts; the footer shows Projects, Analytics and Settings as icons with hidden labels.
- Below 1101px the logo opens and closes the navigator sheet, like the Browse button.
- After a project is opened, My reviews, Analytics and Settings open beside its navigator instead of an empty one; choosing a tab, spec or change returns to the project.
- The logo no longer returns to the workspace. A new Projects item in the navigator footer does that instead: it opens the only accessible project, or the project list.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `workspace-navigation`: the top bar drops the project name and its logo toggles the navigator; the navigator drops the project name, gains a Projects footer item and collapses to an icon rail.

## Impact

- Frontend only: `workspace-page` and `project-overview` templates, components, styles and specs; new `design-system/icon` used by tabs and the rail.
