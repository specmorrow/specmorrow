# Design-system workflow

Use the reference page at `/design-system`, or Storybook (`npm run storybook`, <http://localhost:4400>), to review shared choices before a product screen adopts them. The frontend root is the product landing page.

## Authentication

The frontend uses Keycloak's public `specmorrow-web` client with authorization code and PKCE. Local development runs at `http://localhost:5173`, matching the redirect URI and web origin in `infra/dev/keycloak/realm-specmorrow.json`. `index.html` loads `runtime-config.js`, which the backend serves from `specmorrow.keycloak.authority` and `specmorrow.keycloak.client-id` (ADR sp-036). It sets `window.__SPECMORROW_CONFIG__ = { keycloakAuthority, keycloakClientId }`; the dev server proxies it to the backend. The provider must allow the frontend origin as a redirect URI and web origin. The default authority is `http://localhost:8081/realms/specmorrow`.

1. Add or change shared colors, type, spacing, radius, and focus values in `tokens.css`. Name tokens for their role (`--ds-color-danger`), then consume them from components. Keep screen layout styles with the screen.
2. Add a component only when a screen needs it. Give each component its own folder under `shared/ui/`, mark it `standalone: true`, and keep its Angular file, CSS, and focused test together. Expose native HTML behavior where possible and document variants and states here.
3. Show each new component on the reference page and add a `<component>.stories.ts` next to it. Check default, hover, keyboard focus, disabled, small screens, and reduced motion where applicable. Add a focused interaction test for non-trivial behavior.

## Button

Import `DsButton` from `@shared/ui/button/button` into a standalone component, then write `<button dsButton>Save</button>`. Use `variant="secondary"` for supporting actions and `variant="danger"` for destructive actions; primary is the default. Sizes are `md` (default) and `sm`. The directive defaults to `type="button"`; set `type="submit"` for form submission. Native attributes such as `disabled` and `aria-label`, and Angular `(click)` handlers, work on the button itself.

## Data collection

Import `DataCollection` from `@shared/ui/data-collection/data-collection`. Pass a `label` for the visible panel title, ordered `columns` (`key` and `label`), and `rows` with unique `id` values and `cells` keyed by the column keys. Cell values are text, numbers, or `null`; missing values show as `—`. The table scrolls horizontally on narrow screens. Empty rows show `No items to display.` or the supplied `emptyMessage`.

Set `[selectable]="true"` to make the first cell a native button, then handle `(rowSelected)` in the caller. The component emits the original row and does not fetch, sort, or navigate. Map API records into display rows in the screen that owns the data.

Set `[filterable]="true"` to show a labeled search field in the panel header; `filterPlaceholder` changes its hint. Search ignores case and surrounding spaces, and checks visible cell values plus optional `searchText` on each row (for content such as a spec body that is not displayed). The field stays available when nothing matches.

Columns can set `width`, `appearance: 'code' | 'count'`, and `action: true` for clickable cells. Count cells use the shared rounded Badge; clickable count cells keep a native button around it. Handle `(cellSelected)` to receive the row and column. Set `[maxRows]` for a preview and `footerActionLabel` with `(footerAction)` for actions such as “All specs”. The footer shows `Showing <displayed> of <matching>` after filtering and the preview limit. The caller decides what the footer action does.

## Panel

Import `Panel` from `@shared/ui/panel/panel` and place content inside `<ds-panel>...</ds-panel>`. It supplies a bordered surface with a native `section`; headings, actions, and layout belong to the content.

## Badge

Import `Badge` from `@shared/ui/badge/badge` and place a short label inside `<ds-badge>...</ds-badge>`. The default variant is neutral. Use `variant="added"`, `variant="modified"`, or `variant="removed"` for change counts; use `variant="count"` for a rounded count such as `3 changes`. The caller supplies the text. A badge is informational; wrap it in a native button when the count is an action.

## Stat tiles

Import `Stat` and `Stats` from `@shared/ui/stat/stat`. Place `<ds-stat>` tiles inside `<ds-stats aria-label="...">`, which lays them out in four columns, two below 900px, and one below 400px. Each tile takes a required `value` (text or number) and `label`, plus optional `detail` for a muted supporting line. The value uses tabular numerals. The default `layout="stacked"` shows the label above a large value for headline figures; `layout="inline"` shows a compact value and label on one baseline for summaries. Set `tone="added"`, `"modified"`, or `"removed"` to colour the value like the matching Badge variant. The caller formats the value, including any `+`, `~`, or `−` sign. Assistive technology reads the value before the label in both layouts.

## Decision bar

Import `DecisionBar` from `@shared/ui/decision-bar/decision-bar` and pass `[counts]="{ approved, changesRequested, rejected, pending }"`. It draws one stacked bar, each non-empty state in proportion to its count, and announces all four counts as its accessible name. The fills differ in lightness as well as hue. The caller shows any visible ratio or legend next to it.

## Check mark

Import `CheckMark` from `@shared/ui/check-mark/check-mark` and use `<ds-check-mark />` for the decorative completion tile. It uses the shared success colors and a 72px tile by default; use `size="sm"` for a compact 18px check beside supporting text. Add adjacent text when the completion state needs a label.

## Loading

`<ds-spinner />` is mounted once in the app shell. It floats a small pill at the top centre of the page while anything loads, without blocking the page, and announces the label with `role="status"`. Screens never place it themselves: import `Loading` from `@shared/ui/spinner/loading` and render `<ds-loading label="Loading project…" />` while a request runs. Each rendered marker adds its label to `LoadingStatus`; the pill shows the first label and `(+N more)` for the rest, and disappears when the last marker leaves. The marker keeps its label as hidden text.

Next to the marker, show the empty version of what will appear. Data components take `[loading]="true"`: Data collection keeps its title, columns and disabled filter and shows placeholder rows (up to `maxRows`, at most 5) without a footer; Stat keeps its label and shows a placeholder value; Versions panel shows placeholder entries without hash, date or footer; Decision bar shows an empty pulsing track named "Loading decisions"; Panel shows `skeletonLines` (default 3) placeholder lines instead of its content. For free-form content use `Skeleton` from `@shared/ui/skeleton/skeleton`: `<ds-skeleton [lines]="2" />`, or `[lines]="1" width="4ch"` for a single value. Loading components set `aria-busy`; skeletons are hidden from assistive technology. All motion stops under reduced motion. Compact placeholders in table cells and buttons stay as text.

## Avatars

Import `Avatars` from `@shared/ui/avatars/avatars` and pass display `names`: `<ds-avatars [names]="['Jane Doe']" />`. Each name shows up to two initials in one of six `--ds-avatar-*` tints, chosen from the name so a person keeps the same colour everywhere. More than `max` names (default 3) collapse into a `+N` avatar whose title lists the rest. The group is announced as an image labelled with every name; set `[decorative]="true"` when the name is already visible beside it. Use `size="sm"` (22px) inline with text; `md` (32px) is the default. Data collection columns with `appearance: 'person'` render a small avatar before the cell text.

## Versions panel

Import `VersionsPanel` and `ArchivedVersion` from `@shared/ui/versions-panel/versions-panel`. Pass `baselineHash`, a display-ready `importedAt` string, and `versions` with unique `id`, display-ready `date`, `name`, and optional `added`, `modified`, and `removed` counts. A version with `href` renders as a native link; one without it renders as a button and emits `versionSelected`. Handle `historySelected` in the caller. `auditHref` defaults to `#spec-audit`. The component does not fetch data or choose routes.

## Left menu

Import `LeftMenu`, `MenuGroup`, and `MenuItem` from `@shared/ui/left-menu/left-menu`. Pass ordered `groups`, each with a label and items with unique `id`, `label`, optional `icon`, and optional numeric `count`. Supported icons are `home`, `specs`, `changes`, `archive`, `reviews`, `analytics`, and `settings`. Pass `activeId` to mark the current page, and handle `(itemSelected)` to navigate. The caller filters items by permission and computes counts. Optional `title`, `context`, `baseline`, and `build` inputs supply display text. The brand button collapses and expands the menu; navigation and data loading remain with the caller.

## Text utilities

`utilities.css` holds global classes, loaded from `styles.css` after the tokens, so screens use them without an import. Add `class="ds-eyebrow"` to the short label above a heading: brand colour, `--ds-font-size-xs`, weight 700, uppercase, no margin. A screen may add spacing in its own CSS, such as `.ds-eyebrow { margin-bottom: 3px; }`. Add `class="ds-visually-hidden"` to text that screen readers announce but sighted users do not need, such as a `legend` already implied by the layout or a word replacing a decorative `+` marked `aria-hidden="true"`. Do not use it on focusable elements.

## Segmented control

Import `SegmentedControl` and `SegmentedOption` from `@shared/ui/segmented-control/segmented-control`. Pass a required `label` for the accessible group name, ordered `options` with unique `value` and visible `label`, and bind the selected value with `[(value)]="signal"`, or `[value]` plus `(valueChange)` when the displayed value is derived. The component renders native `type="button"` buttons inside a `role="group"` and marks the selected one with `aria-pressed="true"`; it keeps no state of its own. Give an option an `icon` and `count` to show a compact icon and number; its `label` then becomes the button's accessible name and tooltip. Use it for a single choice between two to five short views or filters. Use tabs when each choice reveals its own panel.

## Text field

Import `DsInput` from `@shared/ui/text-field/text-field` and add `dsInput` to a native `<input>`, `<textarea>`, or `<select>`: `<label for="name">Name</label><input dsInput id="name" />`. The directive only adds the shared `ds-input` style: border, radius, padding, surface, text and placeholder colours, and the focus ring all come from tokens. It fills its container's width; text areas resize vertically. Read-only, `disabled`, and `aria-invalid="true"` fields show distinct states; pair an invalid field with a visible message through `aria-describedby`. Native attributes, label association, and Angular bindings such as `[value]` and `(input)` stay on the element. Keep screen-specific layout, such as a text area's minimum height, in the screen. A `<select>` drops the native control chrome and shows the shared chevron, so it matches the other fields.

## Icon

Import `Icon` from `@shared/ui/icon/icon` and write `<ds-icon name="specs" />` or `name="changes"` for the document icons used by the navigator tabs and rail, and `person`, `mention` or `people` for review activity such as the My reviews tabs. The icon is 1.25em, takes the text colour and is hidden from assistive technology, so give its button or link an accessible name.

## Tabs

Import `Tabs` and `Tab` from `@shared/ui/tabs/tabs`. Pass an accessible `label`, ordered `tabs` with unique `id` and `label`, and the `selected` id; bind `[(selected)]` or handle `(selectedChange)`. The component renders the `tablist` and native tab buttons with `aria-selected` and a roving `tabindex`, so only the selected tab is in the Tab order. Left and Right arrows move focus and selection (wrapping), and Home and End go to the first and last tab. The caller renders the content: give it `role="tabpanel"`, `id="panel-<id>"`, and `aria-labelledby="tab-<id>"`, matching the tab's `aria-controls`. Tab ids must be unique on the page. Set `[stretch]="true"` to share the width equally, for example across a panel header. A tab may also set `icon` (any `ds-icon` name) for a decorative icon before its label and `count` for a badge after it; the selected tab's icon, label and badge use the brand colour, as in the project navigator.

## Alert

Import `Alert` from `@shared/ui/alert/alert` and place the message inside `<ds-alert>...</ds-alert>`. The default `tone="danger"` uses the danger colors and `role="alert"`, so assistive technology announces it immediately; use it for errors. Use `tone="warning"` for a callout that should not interrupt, such as a review note; it uses the warning colors and `role="status"`. Use `tone="success"` for a confirmation that should not interrupt, such as a completed review; it uses the success colors and `role="status"`. Mark one projected element with `dsAlertAction`, for example `<button dsButton dsAlertAction variant="secondary">Retry</button>`, to place a recovery action at the end of the alert; it wraps below the message on narrow screens. The alert has paragraph-like block spacing; screens set any other outer margin through a layout class.

## Dialog

Import `Dialog` from `@shared/ui/dialog/dialog` and place the content inside `<ds-dialog title="…" [(open)]="open">…</ds-dialog>`. It uses the native `dialog` element as a modal: focus stays inside while it is open, Escape, the close button and a click on the backdrop set `open` to false, and the browser returns focus to the opener. The `title` names the dialog through `aria-labelledby`. Mark one projected element with `dsDialogToolbar`, such as a `ds-segmented` view switch, to keep it under the header while the body scrolls. Give the opening button `aria-haspopup="dialog"`. Set `size="small"` for a short confirmation, such as removing a project: it is 480px wide on larger screens; put Cancel before the destructive `variant="danger"` button and keep the dialog open with a `ds-alert` when the action fails. Below 641px every dialog fills the screen.

## Text diff

Import `TextDiff` from `@shared/ui/text-diff/text-diff` and pass `[before]` and `[after]` text with `[view]` set to `split`, `unified` or `rendered`; the screen owns the view switch (usually a `ds-segmented`). Side by side pairs changed lines (or whole paragraphs with `rows="paragraph"`) under `beforeLabel` and `afterLabel`, with line numbers; unified lists every line with its sign; rendered passes runs of lines through `[render]` (Markdown to HTML, sanitized by Angular) and tints removed runs red with a strike and added runs green, the removed text first. `[inline]` renders inline Markdown (bold, code) inside side by side and unified lines on both sides. `hideUnchanged` hides unchanged rows and lines. `[textTemplate]` renders the new side, for example to mark quoted passages; `quoteSource` marks the new side with `data-quote-source` so a screen can take selections from it only. `label` names the comparison for assistive technology. The line diff helpers (`lineDiff`, `paragraphDiff`, `diffRows`) live in `text-diff/diff.ts`.
