import { describe, expect, it } from 'vitest';
import type { OpenSpecSnapshotFileDto } from '../api/generated';
import { capabilityName, groupBaseline, headingCounts, snapshotSummary } from './snapshot-summary';

const file = (path: string, content = '', archived = false): OpenSpecSnapshotFileDto => ({ path, content, archived, contentHash: path });

describe('SP-P-0013 snapshot figures', () => {
  it('Snapshot contains several content types: counts directories and baseline headings only', () => {
    const summary = snapshotSummary([
      file('specs/nested/b/spec.md', '### Requirement: B\n#### Scenario: B'),
      file('specs/a/spec.md', '### Requirement: A\n#### Scenario: A\n#### Scenario: A2'),
      file('changes/new/proposal.md'), file('changes/new/specs/a/spec.md', '### Requirement: Delta'),
      file('changes/archive/old/tasks.md', '', true), file('changes/archive/old/proposal.md', '', true),
      file('archive/older/proposal.md', '', true),
    ]);
    expect(summary.baseline.map(item => item.capability)).toEqual(['a', 'nested/b']);
    expect(summary.requirements).toBe(2); expect(summary.scenarios).toBe(3);
    expect(summary.active.map(item => item.name)).toEqual(['new']);
    expect(summary.archived.map(item => item.name)).toEqual(['old', 'older']);
    expect(summary.active[0].files).toHaveLength(2);
  });

  it('Example headings appear in code: ignores backtick and tilde fences of different lengths', () => {
    expect(headingCounts('```md\n### Requirement: example\n```\n   ~~~~\n#### Scenario: example\n~~~\n### Requirement: still fenced\n~~~~\n  ### Requirement: real\n#### Scenario: real')).toEqual({ requirements: 1, scenarios: 1 });
  });

  it('A content category is absent: returns zeroes and empty lists', () => {
    expect(snapshotSummary([])).toEqual({ baseline: [], requirements: 0, scenarios: 0, active: [], archived: [] });
  });
});

describe('SP-P-0016 grouped baseline', () => {
  it('Browse grouped baseline: groups domains named by frontmatter, totals, General, and unnamed codes', () => {
    const groups = groupBaseline(snapshotSummary([
      file('specs/adm/medical-product/spec.md', '---\ndomain: System Admin\n---\n### Requirement: A'),
      file('specs/adm/organisation/spec.md', '### Requirement: B\n#### Scenario: C'),
      file('specs/bil/invoice/spec.md', '---\ndomain: Billing\n---\n'), file('specs/single/spec.md'), file('specs/new-domain/other/spec.md'),
    ]).baseline);
    expect(groups.map(group => group.name)).toEqual(['System Admin', 'Billing', 'New Domain', 'General']);
    expect(groups[0].requirements).toBe(2); expect(groups[0].scenarios).toBe(1); expect(groups[0].items).toHaveLength(2);
  });

  it('uses readable labels from frontmatter or falls back to the capability slug', () => {
    expect(capabilityName('adm/medical-product', '---\nsidebar_label: "Medical Products"\n---\n')).toBe('Medical Products');
    expect(capabilityName('adm/medical-product', '')).toBe('Medical Product');
    expect(capabilityName('adm/medical-product', '---\nsidebar_label: |\n  Label\n---')).toBe('Medical Product');
  });
});
