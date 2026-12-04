## MODIFIED Requirements

### Requirement: Accessible tabs
The frontend SHALL provide a standalone tabs component that renders caller supplied tabs in order as a labelled tab list following the WAI-ARIA tabs pattern. A tab MAY carry an icon and a count, shown beside its label. The caller SHALL supply the selected tab and render the matching tab panel; the component SHALL emit selection changes without rendering panel content.

#### Scenario: Render configured tabs
- **WHEN** a caller supplies a label, tabs with ids and labels, and a selected id
- **THEN** the component shows a tab list with that accessible label and one tab per item in order, marks only the selected tab with `aria-selected="true"`, and links each tab to its panel with `aria-controls`

#### Scenario: Only the selected tab is tabbable
- **WHEN** the tabs are rendered
- **THEN** the selected tab has `tabindex="0"` and every other tab has `tabindex="-1"`

#### Scenario: Select with a pointer
- **WHEN** a user clicks a tab
- **THEN** that tab becomes selected and the component emits its id

#### Scenario: Move with arrow keys
- **WHEN** a user presses Right Arrow or Left Arrow on a focused tab
- **THEN** focus and selection move to the next or previous tab, wrapping from the last tab to the first and from the first to the last, and the component emits the new id

#### Scenario: Jump with Home and End
- **WHEN** a user presses Home or End on a focused tab
- **THEN** focus and selection move to the first or last tab and the component emits its id

#### Scenario: Other keys
- **WHEN** a user presses a key other than the arrow keys, Home, or End on a focused tab
- **THEN** the selection does not change

#### Scenario: Show an icon and a count
- **WHEN** a caller supplies a tab with the `specs` icon and count 103
- **THEN** the tab shows a decorative icon, its label and the count 103
