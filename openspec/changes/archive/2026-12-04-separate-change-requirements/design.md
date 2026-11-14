## Context

The change view's list column (`project-overview.html`, `changeGroups`) renders one `.po-row` per delta requirement under a `.po-group` heading per delta spec. Rows differ only in text; separation is a 1px bottom border (`review-columns.css`). The requirement page (`requirement-page`) of a change requirement shows `<change name> › <id> <position> of <total> <operation badge>`, where position and total come from `changeRequirements`, the selected delta spec only, and hides previous/next because `open` emits a heading that is resolved in the selected spec.

Mockup agreed with the user: option B (operation edge and ID column) plus the requirement page add-on (breadcrumb, "N of M" across the change, segment strip, previous/next).

Applicable ADRs: sp-023 (design-system foundation: tokens and existing components, no new component without a reuse need), sp-005 (comments), sp-009 (new requirement ID `SP-RV-0060`), sp-010 (spec lint). Backend and test-structure ADRs (sp-001, sp-003, sp-004, sp-008, sp-011, sp-014 to sp-021, sp-024 to sp-034) do not apply to a frontend-only change.

## Goals / Non-Goals

**Goals:** every requirement of a change reads as its own item in the list; on its page the reviewer sees where it sits in the whole change and can step to the neighbouring requirement in any spec.

**Non-Goals:** changing the baseline spec's requirement list or baseline requirement page, the archived change's inline comparison, sorting or filtering the change list, a new design-system component.

## Decisions

### Operation edge and ID column in CSS on the existing row

The row gets an `op-<operation>` class and a two-column grid: a leading column with the ID (prefix kept, e.g. `SP-RV-0015`) and the operation label, and the title, review outcome and open count beside it. The edge is a 4px `border-left` in the success, warning or danger token; renamed uses the border token. The operation stays as text in the leading column, so colour is never the only signal. The `ds-badge` for the operation is dropped from the row; the review outcome keeps its badge. Alternative: separate tiles with gaps (option A). Rejected by the user; it also adds height to every row.

### Spec groups as a filled band

`.po-group` in the change list gets the subtle-surface fill, top and bottom border and full text colour, and its count reads "N requirements". The baseline list does not use `.po-group`, so it is unaffected.

### Position across the change from `changeGroups`

`requirementPage` for a change uses the flattened rows of `changeGroups` (each with its file path) instead of `changeRequirements`, so position, total, previous and next span every delta spec in list order. The page gets the spec name and the full sequence of operations for the strip as inputs. Previous/next emit the requirement row; `project-overview` opens it with `openChangeRequirement({ path, heading })`, which already switches the selected file. Alternative: keep `open` as a heading and look it up. Rejected: the same heading can exist in two delta specs.

### Segment strip is decorative

The strip is `aria-hidden`; the "N of M" text carries the same information for assistive technology.

## Risks / Trade-offs

- Long change lists render one strip segment per requirement; segments shrink with `flex: 1`. Acceptable up to a few dozen requirements; past that the strip is noise but harmless.
