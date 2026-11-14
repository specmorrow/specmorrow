## 1. Change requirement list (SP-RV-0060)

- [x] 1.1 Spec first: `project-overview.spec.ts` asserts each change row leads with ID and operation text and carries `op-<operation>`, and each spec band reads "N requirement(s)".
- [x] 1.2 Template: leading `.po-row-id` column with ID and operation label, `op-<operation>` class, drop the operation badge; band count text.
- [x] 1.3 CSS in `review-columns.css`: operation edge, two-column row, filled spec band. Tokens only (sp-023).

## 2. Requirement page across the change (SP-RV-0043)

- [x] 2.1 Spec first: `project-overview.spec.ts` asserts "2 of 2", spec name and marked strip segment on the second spec's requirement, and next from the first spec opens the second spec's requirement.
- [x] 2.2 `requirementPage`: position, total, previous and next from the flattened `changeGroups` rows with their path; pass spec name and operation sequence.
- [x] 2.3 `requirement-page`: spec name in the navigation, previous/next for change requirements emitting the row, decorative segment strip; `project-overview` opens a stepped change row with `openChangeRequirement`.

## 3. Verify

- [x] 3.1 `openspec validate separate-change-requirements --strict`, `npm test`, `npm run build`.
- [ ] 3.2 Browser check of a change with several requirements over two specs.
