# ADR sp-023: Frontend design-system foundation

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-10-14

Technical Story: Establish the frontend in the replacement Specmorrow repository before migrating product screens.

## Context and Problem Statement

This repository has a Spring service and generated TypeScript API client, but no frontend runtime. The previous checkout has a React application with mixed global and component styles. How should this repository begin an Angular frontend that keeps visual decisions consistent as screens are added?

## Decision Drivers

* Use Angular, the selected framework for the replacement frontend, with TypeScript.
* Keep components independent of page styling and generated transport code.
* Make design decisions visible and reproducible.
* Follow ADR sp-022's full version pinning rule.

## Considered Options

* Angular and TypeScript in a `frontend/` workspace with CSS tokens and a local reference page.
* Continue the React and Vite starter based on the reference checkout.
* Copy the previous frontend and extract shared styles afterward.
* Introduce a third-party component system before product screens exist.

## Decision Outcome

Use a standalone `frontend/` Angular and TypeScript workspace, built with the Angular CLI and unit-tested with Vitest. Commit exact dependency versions and `package-lock.json`. Keep shared semantic tokens and reusable components under `frontend/src/app/shared/ui/`; give each component or directive its own folder, mark it standalone, and add a Storybook story next to it. Product screens import those components or directives. A reference page and Storybook show the current tokens and component states. Add components when a screen needs them and document their variants and accessible behavior.

The app is layered in four parts: `core/` (auth, the generated API client and logic several features share), `shared/` (the design system), `features/` (one folder per page area) and `shell/` (the signed-in workspace, which composes the features). Imports go one way: `shared` imports no other layer, `core` imports `shared`, a feature imports `core` and `shared` but never another feature, and the shell and the root import everything. ESLint (`angular-eslint`, `typescript-eslint` and `eslint-plugin-boundaries`) enforces this, and `./gradlew check` runs it; `.prettierrc` holds the shared Prettier settings. Playwright smoke tests in `frontend/e2e` run against the dev server with the backend and the identity provider stubbed.

The frontend generates its TypeScript client from the OpenAPI contract (sp-015) with `npm run generate-api` into `src/app/core/api/generated`, which is not committed.

### Positive Consequences

* Visual values have one shared owner and can change without editing each screen.
* New components have a runnable place for review and a repeatable build.

### Negative Consequences

* The frontend has its own npm install, test, and build commands alongside Gradle.
* The initial palette is provisional and will need product review before broader use.
* Storybook's Angular builder needs `@angular-devkit/build-angular` (webpack) next to the esbuild-based `@angular/build`.
