## Why

Baseline imports currently retrieve trees and individual blobs through GitHub REST, and archived comparisons add history API traversal. A reusable local Git object database can serve exact revisions and history with incremental fetches while retaining the content and provenance used for reviews.

## What Changes

- Create one private bare Git cache per GitHub App installation and immutable repository identity on each backend instance; no working checkout per spec, change, or user.
- Use short-lived installation credentials for clone/fetch; retain REST for installation verification, repository identity/default branch, and PR metadata.
- Read baseline, archived prior specs, and PR source files from exact Git commits through existing import validation and persistence flows.
- Preserve immutable database snapshots, PR revisions, decisions, authorization, idempotency, and last-successful-data behavior.
- Bound Git execution, storage, and concurrency; rebuild disposable caches after loss.
- Propose explicit amendments to sp-025/sp-028 before implementation. Do not change existing sync triggers or add a history UI.

## Capabilities

### New Capabilities
- `git-source-cache`: private, bounded Git acquisition and exact-revision reads for existing imports.

### Modified Capabilities
None: existing user-facing snapshot, PR, and review contracts remain intact. The new technical capability specifies the transport replacement. Reconcile prerequisite change specs before implementation.

## Impact

Touches OpenSpecImportService, OpenSpecPriorSpecImportService, PullRequestImportService and their callers; GitHub infrastructure/token acquisition; backend runtime image, configuration and storage; import fixtures, unit tests and endpoint integration tests; operational documentation and ADRs. No planned frontend, OpenAPI, generated-client, or database-schema changes. Existing saved data is retained. Native Git is proposed as a runtime prerequisite; benchmark and confirm its suitability before coding.

Dependencies: connect-github-baseline, discover-github-change-prs, and store-archived-prior-specs are still active and their specs must be reconciled before implementation/archive. This proposal does not close their verification gates.
