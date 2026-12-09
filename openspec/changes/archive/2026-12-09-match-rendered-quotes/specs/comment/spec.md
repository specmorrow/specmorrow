## MODIFIED Requirements

### Requirement: `SP-C-0002` A change request can quote a passage and suggest wording
A `CHANGES_REQUESTED` decision MAY carry a quoted passage and suggested wording, each at most 2000 characters. The quote SHALL appear in that requirement's text, scenarios included, in the decided revision, ignoring Markdown emphasis markers, line-leading list, heading and blockquote markers, link targets, backslash escapes and whitespace differences, so text selected from the rendered page matches its source. Both are stored on the opened thread and returned with it. A quote or suggestion on another outcome, or a quote not found in the requirement, SHALL be rejected with 400 and SHALL NOT record a decision.

#### Scenario: Request a change on a passage with suggested wording
- **WHEN** a member requests a change quoting a sentence of the requirement and suggesting replacement wording
- **THEN** the opened thread returns that quote and suggestion

#### Scenario: Quote selected across rendered Markdown
- **WHEN** a member quotes text selected from the rendered requirement that spans a heading, list item or link
- **THEN** the quote is accepted

#### Scenario: Quote not in the requirement
- **WHEN** the quote does not appear in the requirement's text
- **THEN** the request is rejected with 400 and no decision or thread is recorded

#### Scenario: Quote on an approval
- **WHEN** an APPROVED decision carries a quote or suggestion
- **THEN** the request is rejected with 400
