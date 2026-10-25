import { describe, expect, it } from 'vitest';
import { deltaRequirements, diffRows, lineDiff, paragraphDiff, priorVersion, requirementSections, scenarioChanges } from './spec-diff';

const baseline = '# Account\n\n## Requirements\n\n### Requirement: `SP-UA-0001` Profile\nUsers SHALL see a profile.\n\n#### Scenario: Read\n- **WHEN** a user opens it\n- **THEN** it shows\n\n### Requirement: Legacy\nOld rule.\n\n### Requirement: Old name\nNamed rule.\n';
const delta = [
  '## ADDED Requirements', '', '### Requirement: Export', 'Users SHALL export.', '', '#### Scenario: Download', '- **WHEN** asked', '- **THEN** a file is saved', '',
  '## MODIFIED Requirements', '', '### Requirement: `SP-UA-0001` Profile', 'Users SHALL see and edit a profile.', '', '```markdown', '### Requirement: Fenced example', '```', '',
  '#### Scenario: Read', '- **WHEN** a user opens it', '- **THEN** it shows', '',
  '## REMOVED Requirements', '', '### Requirement: Legacy', '**Reason**: replaced', '',
  '## RENAMED Requirements', '', '- FROM: `### Requirement: Old name`', '- TO: `### Requirement: New name`',
].join('\r\n');

describe('spec diff', () => {
  it('parses delta operations and ignores fenced examples', () => {
    expect(deltaRequirements(delta).map(item => [item.operation, item.heading])).toEqual([
      ['ADDED', 'Export'], ['MODIFIED', '`SP-UA-0001` Profile'], ['REMOVED', 'Legacy'], ['RENAMED', 'New name'],
    ]);
    expect(deltaRequirements(delta)[3].from).toBe('Old name');
    expect(deltaRequirements(delta)[1].section?.body).toContain('```markdown\n### Requirement: Fenced example\n```');
  });

  it('keeps the old name on a requirement that is renamed and modified', () => {
    const both = '## RENAMED Requirements\n- FROM: `### Requirement: Old`\n- TO: `### Requirement: New`\n\n## MODIFIED Requirements\n### Requirement: New\nChanged.\n';
    expect(deltaRequirements(both).map(item => [item.operation, item.heading, item.from])).toEqual([['MODIFIED', 'New', 'Old']]);
  });

  it('extracts baseline requirement bodies and scenarios', () => {
    const profile = requirementSections(baseline)[0];
    expect(profile).toMatchObject({ heading: '`SP-UA-0001` Profile', operation: null, body: 'Users SHALL see a profile.' });
    expect(profile.scenarios).toEqual([{ title: 'Read', text: '- **WHEN** a user opens it\n- **THEN** it shows' }]);
  });

  it('diffs a modified requirement into paired side-by-side rows', () => {
    const diff = lineDiff('a\nb\nc', 'a\nB\nc\nd');
    expect(diff).toEqual([{ kind: 'same', text: 'a' }, { kind: 'added', text: 'B' }, { kind: 'removed', text: 'b' }, { kind: 'same', text: 'c' }, { kind: 'added', text: 'd' }]);
    expect(diffRows(diff)).toEqual([{ kind: 'same', before: 'a', after: 'a' }, { kind: 'changed', before: 'b', after: 'B' }, { kind: 'same', before: 'c', after: 'c' }, { kind: 'changed', before: undefined, after: 'd' }]);
  });

  it('compares whole paragraphs for side-by-side rows', () => {
    expect(paragraphDiff('One\nline.\n\nTwo.', 'One\nline.\r\n\r\nTwo changed.')).toEqual([{ kind: 'same', text: 'One\nline.' }, { kind: 'added', text: 'Two changed.' }, { kind: 'removed', text: 'Two.' }]);
  });

  it('treats added and removed requirements as one-sided and normalises CRLF', () => {
    expect(lineDiff('', 'x\r\ny').every(line => line.kind === 'added')).toBe(true);
    expect(lineDiff('x\ny', '').every(line => line.kind === 'removed')).toBe(true);
    expect(lineDiff('x\r\ny', 'x\ny').every(line => line.kind === 'same')).toBe(true);
  });

  it('classifies scenario changes and detects no difference', () => {
    const before = requirementSections(baseline)[0];
    const after = deltaRequirements(delta)[1].section!;
    expect(scenarioChanges(before, after).map(item => item.status)).toEqual(['UNCHANGED']);
    expect(scenarioChanges(undefined, deltaRequirements(delta)[0].section).map(item => item.status)).toEqual(['ADDED']);
    expect(scenarioChanges(before, undefined).map(item => item.status)).toEqual(['REMOVED']);
    const changed = { ...after, scenarios: [{ title: 'Read', text: 'different' }] };
    expect(scenarioChanges(before, changed)[0].status).toBe('CHANGED');
  });

  it('returns no baseline section for a missing heading', () => {
    expect(requirementSections(baseline).find(item => item.heading === 'Missing')).toBeUndefined();
  });

  it('reconstructs the prior version from earlier archives, following renames and removals', () => {
    const newest = '## RENAMED Requirements\n- FROM: `### Requirement: Old`\n- TO: `### Requirement: New`\n';
    const older = '## MODIFIED Requirements\n### Requirement: Old\nSecond text.\n';
    const oldest = '## ADDED Requirements\n### Requirement: Old\nFirst text.\n\n## REMOVED Requirements\n### Requirement: Gone\n';
    expect(priorVersion([newest, older, oldest], 'New')?.section?.body).toBe('Second text.');
    expect(priorVersion([oldest], 'Old')?.section?.body).toBe('First text.');
    expect(priorVersion([oldest], 'Gone')).toEqual({ absent: true });
    expect(priorVersion([older], 'Unknown')).toBeUndefined();
  });
});
