---
sidebar_label: Workspace Navigation
---

# Workspace Navigation Specification

## Purpose

Bookmarkable navigation for workspace sections and settings.

## Requirements

### Requirement: Workspace navigation is bookmarkable

The application SHALL encode the active workspace section in the URL path: `/` for Overview, `/<section>` for other main sections, and `/settings/<tab>` for Settings. On initial load and browser history navigation, the application SHALL restore the section represented by the path. Unknown paths SHALL fall back to Overview, and a Settings Accounts path unavailable to the signed-in user SHALL redirect to My profile. Existing query-based Settings URLs SHALL be canonicalized to their corresponding paths. Navigating to another workspace section or settings tab SHALL close transient create and edit forms; revisiting a settings tab SHALL show its overview.

#### Scenario: Open a bookmarked settings section
- **WHEN** an authenticated user opens `/settings/<tab>` for an available settings section
- **THEN** the application displays the matching settings section overview

#### Scenario: Refresh a settings section
- **WHEN** an authenticated user refreshes a bookmarked settings URL
- **THEN** the same settings section overview remains selected

#### Scenario: Navigate browser history
- **WHEN** a user changes workspace sections and uses browser back or forward
- **THEN** the application restores the corresponding section overview from the URL

#### Scenario: Return to a settings overview after editing
- **WHEN** a user opens a create or edit form, navigates to another workspace section or settings tab, then returns
- **THEN** the selected settings tab overview is displayed without the previous form

### Requirement: Project overview navigation is bookmarkable

The application SHALL recognize `/projects/<internalRef>` as a project overview route before applying the unknown-path fallback. Direct navigation, refresh, and browser history SHALL restore the project subject to authentication and project access. The root `/` SHALL open the only accessible project automatically when exactly one exists, replacing the landing history entry; otherwise it SHALL show the workspace Overview. Other routes and late project-list results SHALL preserve the selected section, and existing workspace and Settings paths SHALL retain their behavior. Project references in routes SHALL use the existing API reference rather than database identifiers. A file opened within the overview MAY remain transient page state; file deep links are outside this change.

#### Scenario: Automatically open the only project
- **WHEN** a member opens the workspace Overview with exactly one accessible project, including via Projects in the navigator footer
- **THEN** its project overview opens automatically and replaces the landing history entry

#### Scenario: Preserve a section during project loading
- **WHEN** a member leaves the workspace Overview before a sole-project list finishes loading
- **THEN** the selected section remains open

#### Scenario: Open or refresh a project bookmark
- **WHEN** an authenticated member directly opens or refreshes `/projects/<internalRef>`
- **THEN** the application restores that project's overview after checking access

#### Scenario: Sign in from a project bookmark
- **WHEN** an unauthenticated user opens a project overview bookmark and signs in
- **THEN** the application restores the requested overview if access is granted and otherwise shows the unavailable state

#### Scenario: Navigate project history
- **WHEN** a user opens two project overviews and navigates back or forward
- **THEN** the overview matching the current URL is loaded

#### Scenario: Return to the workspace
- **WHEN** a member selects Projects in the navigator footer
- **THEN** the only accessible project opens, or the root workspace Overview and accessible-project list appear when there are zero or multiple projects

#### Scenario: Existing paths remain available
- **WHEN** a user opens an existing workspace or Settings path or an unknown path
- **THEN** existing section navigation, Settings authorization, and unknown-path fallback behavior remain unchanged

#### Scenario: Overview menu returns to the selected project
- **WHEN** a member has opened a project, visits another workspace section and then selects Projects in the navigator footer
- **THEN** the only accessible project's overview opens at its project URL, or with several projects the workspace project list appears from which the member reopens it

#### Scenario: All projects clears the selected project
- **WHEN** a member selects Projects in the navigator footer
- **THEN** with multiple accessible projects, the workspace project list remains visible until another project is opened

### Requirement: Project changes and archive have dedicated views
The workspace SHALL provide bookmarkable `/projects/<internalRef>/changes` and `/projects/<internalRef>/archive` views. Overview preview links and the navigator's Changes switch SHALL open the matching selected-project view, with the archive view showing the navigator on Changes. These views SHALL list all corresponding saved changes and preserve source-file access and project authorization. Direct loads and browser history SHALL restore the selected project and section. The navigator's Specs switch SHALL return to that project's overview.

#### Scenario: Open a complete change or archive list
- **WHEN** a member selects All changes or View archive on the project overview
- **THEN** the corresponding dedicated project route lists every saved entry of that category

#### Scenario: Restore project list navigation
- **WHEN** a member directly opens, refreshes, or uses browser history for a project Changes or Archive URL
- **THEN** the matching project and list section are restored with the navigator on Changes, and Specs returns to its project overview

### Requirement: The workspace has a top bar

The workspace SHALL show a top bar with the product logo, which collapses and expands the navigator, My reviews, and the signed-in user's name opening a menu with My profile and Sign out. Neither the top bar nor the navigator SHALL repeat the open project's name, which the page heading shows. The menu SHALL be a keyboard-operable button announcing its expansion and SHALL close on Escape.

#### Scenario: Open my profile
- **WHEN** a member opens the name menu and selects My profile
- **THEN** Settings → My profile opens at `/settings/profile`

#### Scenario: Sign out
- **WHEN** a member opens the name menu and selects Sign out
- **THEN** the browser session ends as in browser sign-out

#### Scenario: Project name only in the page heading
- **WHEN** a member opens project Alpha
- **THEN** the page heading shows "Alpha" and neither the top bar nor the navigator shows a project name

### Requirement: The workspace has a navigator column

Outside a project, projects SHALL appear only in the main Overview. Inside a project it SHALL offer Specs and Changes tabs at its top, each with an icon and a count badge (the specs in the baseline and the open changes), the selected tab underlined: Specs lists the baseline specs grouped by domain with requirement counts and marks the open spec; Changes lists the open changes with review state and decided count, then the archived changes grouped by date, newest first. A footer fixed to its bottom SHALL hold Analytics and Settings. Below 1100px wide it SHALL open from a Browse button as a sheet.

#### Scenario: Browse projects
- **WHEN** a member opens the workspace Overview without a selected project
- **THEN** accessible projects appear in the main content only and the navigator retains its Analytics and Settings footer

#### Scenario: Browse specs
- **WHEN** a member opens a project with specs in the adm and bil domains, which declare the names System Admin and Billing
- **THEN** the navigator shows System Admin and Billing with their requirement counts, and selecting Billing's Premium Calculation opens that spec and marks it

#### Scenario: Browse changes
- **WHEN** a member switches the navigator to Changes in a project with four open and 89 archived changes
- **THEN** the four open changes are listed with their review state, followed by the archived changes grouped by date with the newest date open

#### Scenario: Reach a workspace section
- **WHEN** a member selects Analytics in the navigator's footer
- **THEN** the Analytics view opens at its URL

#### Scenario: Switch with tabs
- **WHEN** a member views the navigator of a project with 103 baseline specs and 4 open changes
- **THEN** it shows a Specs tab with count 103 and a Changes tab with count 4, the selected one marked with `aria-selected`, and choosing Changes opens the changes view

### Requirement: The navigator collapses to an icon rail

On screens 1101px and wider, selecting the product logo SHALL collapse the navigator to a narrow icon rail and selecting it again SHALL expand it; the logo SHALL announce whether the navigator is expanded. The rail SHALL keep Specs and Changes inside a project, each with its count, and the footer's Projects, Analytics and Settings, as icon buttons with accessible names. The choice SHALL be remembered in the browser. Below 1101px the logo SHALL open and close the navigator sheet instead.

#### Scenario: Collapse and expand
- **WHEN** a member selects the logo while the navigator is expanded
- **THEN** the navigator becomes an icon rail, the logo reports it collapsed, and selecting the logo again restores the full navigator

#### Scenario: Browse from the rail
- **WHEN** a member selects the Changes icon in the rail of a project
- **THEN** the project's changes view opens and the Changes icon is marked current

#### Scenario: Remember the choice
- **WHEN** a member collapses the navigator and reloads the workspace
- **THEN** the navigator opens as an icon rail

#### Scenario: Narrow screen
- **WHEN** a member selects the logo on a screen narrower than 1101px
- **THEN** the navigator sheet opens or closes and no rail is shown

### Requirement: The project navigator stays beside workspace sections

After a member has opened a project, My reviews, Analytics and Settings SHALL open in the content area beside that project's navigator, which SHALL keep its Specs and Changes tabs and lists. Choosing a tab, spec or change in the navigator SHALL return to the project with that choice. Projects in the navigator footer SHALL leave the project, after which those sections show the workspace navigator.

#### Scenario: Visit Analytics from a project
- **WHEN** a member opens project Alpha and then selects Analytics
- **THEN** Analytics opens at `/analytics` beside Alpha's navigator with its Specs and Changes tabs

#### Scenario: Return through the navigator
- **WHEN** the member then selects the Changes tab or a spec in that navigator
- **THEN** Alpha's matching view opens at its project URL

