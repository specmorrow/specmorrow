## Why

The browser tab title says "Specmorrow Design System" on every page, and the product ships a public `/design-system` page plus a landing-page link to it. Storybook already shows every component. The reference page is a duplicate that does not belong in the product.

## What Changes

- Tab title becomes "Specmorrow".
- Remove the `/design-system` page and the landing-page footer link.
- Storybook is the only design-system reference.

## Impact

- `frontend/src/index.html`, `frontend/src/app/app.*`, `frontend/src/app/features/design-system-page/` (deleted), `frontend/src/app/features/landing-page/`.
- Spec `frontend-design-system`: reference requirement and two scenarios move from the page to Storybook.
