---
sidebar_label: Frontend Design System
---

# Frontend Design System Specification

## Purpose
Defines the reproducible frontend workspace and the shared tokens, Button behavior, and reference page that guide new screens.

## Requirements

### Requirement: Reproducible frontend workspace
The repository SHALL provide a standalone Angular and TypeScript frontend with exact dependency versions, a lockfile, and commands to develop, test, and build it.

#### Scenario: Fresh frontend setup
- **WHEN** a contributor installs the documented Node version and runs the documented install and build commands
- **THEN** the Angular frontend builds without requiring the backend or generated API client at runtime

### Requirement: Shared semantic tokens
The frontend SHALL define shared semantic color, typography, spacing, radius, and focus tokens in one design-system location, and reusable components SHALL consume those tokens.

#### Scenario: Change a shared visual value
- **WHEN** a contributor updates a shared token
- **THEN** components using that token reflect the change without editing page-specific styles

### Requirement: Accessible shared Button
The frontend SHALL provide a reusable Button with primary, secondary, and danger variants, small and medium sizes, visible focus and disabled states, and native button semantics. The default type SHALL be `button`; callers SHALL be able to request `submit`.

#### Scenario: Activate an enabled Button
- **WHEN** a user activates an enabled Button with a mouse or keyboard
- **THEN** its supplied action runs with native button behavior

#### Scenario: Disabled Button
- **WHEN** a Button is disabled
- **THEN** it is visibly disabled and cannot activate its action

### Requirement: Visible design-system reference
The frontend SHALL provide a runnable Storybook showing the initial tokens and Button variants, sizes, and states, with contributor guidance for adding further components. The product SHALL NOT serve a design-system page.

#### Scenario: Review the initial system
- **WHEN** a contributor runs `npm run storybook`
- **THEN** Storybook displays the token samples and Button examples without signing in

#### Scenario: No design-system page in the product
- **WHEN** a user opens `/design-system` or the landing page
- **THEN** no design-system page or link to one is shown, and the browser tab title is "Specmorrow"

### Requirement: Standalone component structure
Each frontend component or directive SHALL be standalone and SHALL keep its implementation and focused tests in its own folder.

#### Scenario: Add a design-system component
- **WHEN** a contributor adds a reusable design-system component or directive
- **THEN** it has a dedicated folder and can be imported directly by another standalone component

### Requirement: Data driven collection display
The frontend SHALL provide a standalone data collection component in its own folder that renders caller supplied columns and rows as a titled table panel without loading data itself. The panel SHALL place an optional filter in its header and displayed and matching row counts plus an optional action in its footer.

#### Scenario: Render a table panel
- **WHEN** a caller supplies a title, columns, and rows
- **THEN** the component displays one bordered panel with a visible title, a semantic table with a caption and column headings, and cells in the configured order

#### Scenario: Render cell treatments
- **WHEN** columns request code or count-pill treatment
- **THEN** populated cells use that treatment, missing cells show a dash, and configured cell actions emit the selected row and column

#### Scenario: No rows
- **WHEN** the supplied rows are empty
- **THEN** the panel displays an empty message without table rows

#### Scenario: Activate a selectable row
- **WHEN** a user activates a row's primary action with a mouse or keyboard
- **THEN** the component emits the selected row without navigating or changing the data

#### Scenario: Filter rows
- **WHEN** filtering is enabled and a user enters a query matching a visible cell or caller supplied searchable text
- **THEN** the table shows only matching rows, ignoring case and surrounding query spaces

#### Scenario: No filter matches
- **WHEN** filtering is enabled and no supplied row matches the query
- **THEN** the panel shows a no-match message and keeps the search field available for editing

#### Scenario: Preview and footer totals
- **WHEN** a caller limits the preview
- **THEN** the table shows at most that many filtered rows and the footer reports displayed rows out of all matching rows

#### Scenario: Footer action
- **WHEN** a caller configures a footer action and a user activates it
- **THEN** the component emits the action without deciding how to navigate or expand the list

### Requirement: Data driven left menu
The frontend SHALL provide a standalone left menu that renders caller supplied navigation groups and items in order. The caller SHALL supply the active item and handle selection; the component SHALL not fetch data or navigate on its own. A layout that hosts the menu SHALL size the menu's column to the menu's current width, so that the main area widens when the menu collapses and narrows again when it expands.

#### Scenario: Render configured navigation
- **WHEN** a caller supplies groups with item labels, icons, and optional counts
- **THEN** the menu shows those groups and items in order, including zero counts, and marks the configured active item as the current page

#### Scenario: Select an item
- **WHEN** a user activates a menu item with a mouse or keyboard
- **THEN** the component emits that item for the caller to handle

#### Scenario: Collapse the menu
- **WHEN** a user collapses the menu
- **THEN** item labels and footer details are hidden, items remain accessible by name, the user can expand the menu again, and the workspace main area resizes to fill the width the menu no longer uses

#### Scenario: Optional context
- **WHEN** the caller supplies brand context and baseline or build details
- **THEN** the menu displays them without deriving project data itself

### Requirement: Shared text utilities
The frontend SHALL provide global design-system classes `ds-visually-hidden` and `ds-eyebrow`, defined once from shared tokens and loaded for every screen without an import. `ds-visually-hidden` SHALL hide content visually while keeping it available to assistive technology. `ds-eyebrow` SHALL render a small uppercase label in the brand color with no margin. Screens SHALL use these classes instead of defining their own screen-reader-only or eyebrow styles.

#### Scenario: Screen-reader-only text
- **WHEN** a screen marks text with `ds-visually-hidden`
- **THEN** the text occupies no visible space, stays in the accessibility tree, and is announced by screen readers

#### Scenario: Eyebrow label
- **WHEN** a screen marks a label with `ds-eyebrow`
- **THEN** the label uses the brand color token, the extra-small font size token, bold uppercase letters, and no margin unless the screen adds its own spacing

#### Scenario: Review the utilities
- **WHEN** a contributor opens Storybook
- **THEN** it shows a text utilities story with an eyebrow example and visually hidden text

#### Scenario: No screen copies
- **WHEN** a contributor searches the screen styles for screen-reader-only or eyebrow rules
- **THEN** none define them; screens use the shared classes, except the landing page's marketing preview label

### Requirement: Shared segmented control
The frontend SHALL provide a standalone segmented control that renders caller supplied options as native `type="button"` toggle buttons inside a group with an accessible label. Only the option matching the caller supplied value SHALL be marked pressed. The component SHALL emit the activated option's value and SHALL not keep selection state of its own. Screens offering a single choice between a few views or filters SHALL use it instead of hand-rolled toggle groups.

#### Scenario: Render options
- **WHEN** a caller supplies a label, ordered options, and a selected value
- **THEN** the component shows a group named by the label containing one native button per option in order, and only the selected option's button has `aria-pressed="true"`

#### Scenario: Select an option
- **WHEN** a user activates an option's button with a mouse or keyboard
- **THEN** the component emits that option's value, the caller's bound value updates, and the pressed state moves to that button

#### Scenario: Caller changes the value
- **WHEN** the caller changes the bound value
- **THEN** the pressed state moves to the matching option without user interaction

#### Scenario: Screens adopt the control
- **WHEN** a user views the specification format or grouping switch in the project overview, or the compare view or request status filter in the change comparison
- **THEN** each is rendered by the shared segmented control with the same option labels and behaviour as before

### Requirement: Stat tiles
The frontend SHALL provide a standalone stat tile that shows a caller supplied value in tabular numerals and a label, with an optional detail line, an optional `added`, `modified`, or `removed` tone, and a `stacked` or `inline` layout. It SHALL provide a stat grid that shows tiles in four columns, two columns at 900px or narrower, and one column at 400px or narrower. Both SHALL use shared tokens only.

#### Scenario: Show a headline figure
- **WHEN** a caller supplies a value, a label, and a detail with the default layout
- **THEN** the tile shows the label above a large value and the detail below it, and assistive technology reads the value before the label

#### Scenario: Show a compact change count
- **WHEN** a caller supplies `layout="inline"` with a value and label
- **THEN** the tile shows the value and label on one baseline without a detail line

#### Scenario: Apply a change tone
- **WHEN** a caller sets `tone` to `added`, `modified`, or `removed`
- **THEN** the value uses the success, warning, or danger colour that the matching Badge variant uses

#### Scenario: Lay out figures responsively
- **WHEN** a caller places four tiles in a stat grid
- **THEN** the grid shows four columns on wide screens, two at 900px or narrower, and one at 400px or narrower

#### Scenario: Reference example
- **WHEN** a contributor opens the Stat story in Storybook
- **THEN** it shows stacked tiles and inline tiles with each tone

### Requirement: Shared text field style
The frontend SHALL provide a standalone `dsInput` attribute directive that applies one token-based field style to native `input`, `textarea`, and `select` elements, with a visible focus ring and distinct read-only, disabled, and invalid states. Text areas SHALL resize only vertically. The native element SHALL keep its attributes, label association, and form bindings.

#### Scenario: Style native fields
- **WHEN** a screen adds `dsInput` to an `input`, a `textarea`, and a `select`
- **THEN** each element receives the shared field style, and other inputs such as checkboxes do not

#### Scenario: Keep native behaviour
- **WHEN** a field with `dsInput` has an associated label, native attributes such as `placeholder`, `disabled`, `rows`, or `maxlength`, and a value binding
- **THEN** the label still names the field, the attributes keep their native effect, and typing updates the bound value

#### Scenario: Show an invalid field
- **WHEN** a screen sets `aria-invalid="true"` on a field with `dsInput`
- **THEN** the field shows the danger border colour and keeps the attribute for assistive technology

#### Scenario: Use tokens only
- **WHEN** a contributor reviews the shared field stylesheet
- **THEN** every colour, radius, spacing, and focus value comes from a design-system token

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

### Requirement: Shared inline alert
The frontend SHALL provide a standalone alert component for inline messages with a `danger` tone by default and a `warning` tone. A danger alert SHALL use `role="alert"`; a warning alert SHALL use `role="status"` so it does not interrupt. The alert SHALL accept an optional projected action and SHALL use shared tokens for its colors. Screens that show inline error messages or warning callouts SHALL use the shared alert.

#### Scenario: Show an error
- **WHEN** a caller renders an alert without a tone
- **THEN** the message uses the danger colors and the alert element has `role="alert"`

#### Scenario: Show a warning
- **WHEN** a caller renders an alert with the warning tone
- **THEN** the message uses the warning colors and the alert element has `role="status"`

#### Scenario: Run an alert action
- **WHEN** a caller projects an action into the alert and a user activates it
- **THEN** the action is shown after the message inside the alert and its handler runs

#### Scenario: Screen error message
- **WHEN** a screen such as analytics or project members cannot load its data
- **THEN** it shows the unchanged error text in the shared alert with `role="alert"`

### Requirement: Shared loading popup
The frontend SHALL show one shared spinner popup while any screen region is loading. Screens SHALL mark a loading region with a loading marker that carries its label. The popup SHALL show a turning ring beside the first active label, SHALL state how many more regions are loading, and SHALL disappear when none is loading. Screens SHALL NOT show loading messages as inline status lines.

#### Scenario: Show loading
- **WHEN** a screen renders a loading marker with the label "Loading project…"
- **THEN** the popup shows "Loading project…" beside the ring

#### Scenario: Several regions load
- **WHEN** two loading markers are rendered at the same time
- **THEN** the popup shows the first label followed by "(+1 more)"

#### Scenario: Loading ends
- **WHEN** the last loading marker is removed
- **THEN** the popup shows no label and no ring

### Requirement: Accessible loading popup
The loading popup SHALL announce its label with `role="status"`, SHALL NOT block interaction with the page, SHALL use shared tokens for its colors, and SHALL NOT rotate its ring when the user prefers reduced motion.

#### Scenario: Announce loading
- **WHEN** the popup shows a label
- **THEN** the popup element has `role="status"` and the page behind it stays usable

#### Scenario: Reduced motion
- **WHEN** the user prefers reduced motion
- **THEN** the ring is shown without rotating

### Requirement: Loading states of components
The data collection, stat tile, versions panel, decision bar and panel components SHALL offer a loading option. A loading component SHALL keep its frame, title and labels and show placeholder content instead of data, without empty-state messages, footers or actions. The frontend SHALL provide a standalone skeleton component for free-form loading content.

#### Scenario: Data collection loads
- **WHEN** a data collection with columns "Name" and "Count", a filter and a preview limit of 3 is loading
- **THEN** it shows its title and both column headers, three placeholder rows, a disabled filter, and no empty message or footer

#### Scenario: Stat tile loads
- **WHEN** a stat tile labelled "Requirements" is loading
- **THEN** it shows the label and a placeholder in place of the value

### Requirement: Accessible loading states
A loading component SHALL set `aria-busy`. Placeholders SHALL be hidden from assistive technology and SHALL NOT animate when the user prefers reduced motion. While a screen region loads, it SHALL show the loading version of the components that will appear there.

#### Scenario: Screen region loads
- **WHEN** the workspace project list is loading
- **THEN** it shows the "Your projects" data collection with `aria-busy` and placeholder rows, and the popup shows "Loading projects…"
