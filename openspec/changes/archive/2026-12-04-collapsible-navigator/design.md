# Design

## Decisions

- **Logo toggles, Projects returns.** The member chose the logo as the collapse control. Returning to the workspace moves to a Projects item at the start of the navigator footer, so it stays reachable in both the full navigator and the rail.
- **State in the workspace page.** `navCollapsed` lives in `WorkspacePage` with the logo and is stored under `specmorrow.navCollapsed` in `localStorage` (reads and writes wrapped in try/catch; the page works without storage). `navRail` combines it with a `(min-width: 1101px)` media query so the sheet layout below 1101px never shows the rail. The project overview receives it as a `navCollapsed` input.
- **One width variable.** The rail sets `--workspace-nav-width: 56px` on `.workspace-frame`, the same variable both navigators already use, so no layout duplicates the width.
- **Rail items are buttons, not tabs.** A vertical icon strip is navigation, not a tab list; each item is a button with `aria-label` "Specs, 103" and `aria-current` for the open mode. Footer labels stay in the DOM, visually hidden, so names do not change.
- **Shared icon.** The document icons move into `ds-icon` so the tabs and the rail draw the same shapes.
- **Navigator beside other sections.** The navigator is part of the project overview, so `WorkspacePage` keeps the overview mounted for the last opened project (`projectShell`) and projects My reviews, Analytics or Settings into its content area through `[workspaceSection]` while `away` is set. Any navigator choice emits the current section so the workspace reopens the project without resetting the selection. The section views live in one `#sectionView` template used in both layouts.
