# ADR sp-034: The GitHub App approves pull requests whose changes are fully approved

* Status: accepted
* Deciders: @mdasberg
* Date: 2026-11-09

## Context and Problem Statement

Reviewers decide on every requirement of a PR change in Specmorrow (`SP-RV-0004`), but the pull request still needs a separate GitHub approval. sp-025 rule 3 keeps GitHub access read-only, and sp-026 rule 5 grants only `Pull requests: read`. Submitting the approval from Specmorrow needs write access, and the review needs a GitHub identity.

## Decision Drivers

* No individual user's GitHub credential in Specmorrow (sp-025).
* A GitHub failure must never fail or undo a saved decision.
* At most one approval per PR head commit.

## Considered Options

* The project's GitHub App submits the review as its bot account, naming the approving members in the body.
* Each reviewer links a GitHub account (user-to-server OAuth) and the review is submitted as that person.
* A shared machine-user account with a personal access token.

## Decision Outcome

Chosen option: "the project's GitHub App submits the review", because it reuses the installation-token boundary of sp-025 and needs no stored user credential.

1. GitHub Apps used by Specmorrow SHALL be granted `Pull requests: write`. This amends sp-025 rule 3 and sp-026 rule 5: access stays read-only except for submitting a pull request review under `SP-RV-0057`. Contents stay read-only.
2. The review SHALL be submitted with the installation token of the project's active binding, so GitHub shows the App's bot account as the reviewer. The body names approving members by display name only (sp-032), never by email or subject.
3. The review SHALL be submitted after the decision commits, from a Spring Modulith event listener. The event publication registry and `OutboxResubmitService` retry transient failures. A refused request (403, 404, 422) is recorded and not retried.
4. A `pull_request_approval` row, unique per repository, PR and head commit, SHALL be claimed in the listener's transaction before the GitHub call, so concurrent or repeated deliveries submit once.
5. Specmorrow SHALL NOT dismiss reviews, merge pull requests or change repository settings.

### Positive Consequences

* A fully approved change gets its GitHub approval without a second manual step.
* No user tokens, OAuth consent or token refresh to manage.

### Negative Consequences

* Operators must grant `Pull requests: write` and each installation must accept the updated permissions. Until then, reviews are refused and logged.
* Whether the App's approval counts toward required reviews depends on each repository's branch protection, rulesets and CODEOWNERS. Specmorrow does not change those.
* A crash after GitHub accepts the review but before the claim commits can submit a duplicate approval on retry.

## Links

* Amends [sp-025](sp-025-github-app-project-source-snapshots.md) rule 3
* Amends [sp-026](sp-026-github-change-pr-discovery.md) rule 5
* Amended by [sp-035](sp-035-approve-specs-before-implementation.md) (rule 1)
* [sp-032](sp-032-actor-names-resolved-from-keycloak.md)
* [Change proposal](../../openspec/changes/approve-pr-when-change-approved/proposal.md)
* Amended by [sp-041](sp-041-mcp-tool-contract.md) (rules 1 and 5: change pull request creation; no approval of proposal pull requests)
