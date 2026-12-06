---
sidebar_label: Frontend Design System
---

## MODIFIED Requirements

### Requirement: Visible design-system reference
The frontend SHALL provide a runnable Storybook showing the initial tokens and Button variants, sizes, and states, with contributor guidance for adding further components. The product SHALL NOT serve a design-system page.

#### Scenario: Review the initial system
- **WHEN** a contributor runs `npm run storybook`
- **THEN** Storybook displays the token samples and Button examples without signing in

#### Scenario: No design-system page in the product
- **WHEN** a user opens `/design-system` or the landing page
- **THEN** no design-system page or link to one is shown, and the browser tab title is "Specmorrow"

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
