## Context

ADR sp-025 defines default-branch snapshots. ADR sp-026 isolates PR decisions. ADR sp-031 covers baseline decision reads. ADR sp-034 governs outbound GitHub approval.

## Goals

Support both source layouts and preserve the reviewer, decision time and source PR when showing approval on the spec.

## Decisions

Extend PR import to group changed files by actual change root at the saved head. For a move, import the destination once. Use the same review eligibility rules for either root.

Reconcile when both a confirmed merge into the tracked branch and a baseline snapshot containing that merge are available. Retry when either arrives first. Associate the reviewed delta with its resulting capability, requirement and exact reviewed wording at merge. Preserve the PR event and deduplicate by source decision and target requirement revision. Later baseline decisions take precedence. Changes merged in active form can await a later archive that applies the delta to the baseline, using traceable change identity.

For an active-to-archive move across PR heads, link the archived destination to the prior change within the same repository and PR. Resolve each requirement by capability, requirement identity and reviewed section content. Reuse its original decision across the path change only when the correspondence is unambiguous.

## Risks

Ambiguous lineage or edited wording could attribute approval to the wrong text. Require verifiable lineage and matching wording before displaying approval.
