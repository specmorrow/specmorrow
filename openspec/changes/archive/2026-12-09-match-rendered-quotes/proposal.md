# Proposal

## Why

A member selects text on the requirement page and requests a change. The page sends the selected text as the quote, but the backend compares it with the Markdown source, ignoring only emphasis markers and whitespace. A selection across a list item, heading or link contains none of the source's `- `, `####` or `(url)`, so the request is rejected with "The quote does not appear in the requirement text".

## What Changes

- A pull request the proposal tool opens has a Conventional Commits title, `docs(openspec): propose change <name>`, and the same commit message. It was `Propose change: <name>`, which the repository's title lint rejects.

- The quote match also ignores list, heading and blockquote markers at the start of a line, link targets (`[label](url)` reads as `label`) and backslash escapes.

- `propose_change` takes optional `clarifications` (question and answer pairs). When the proposal answers a change request they are posted as one reply on it before the pull request opens; otherwise they are dropped. A retry after a failed pull request posts them again.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `comment`: SP-C-0002 matches a quote against the rendered words of the requirement.
- `spec-knowledge`: SP-K-0013 gives the proposal pull request a Conventional Commits title; new SP-K-0024 posts the proposal's questions and answers on the change request.

## Impact

- `ChangeRequestThreadMutationService.plain`, its tests, `CHANGELOG.md`.
