import type { ChangeReviewSummaryDto, RequirementReviewDto } from '@core/api/generated';
import { outcomeTotals, requirementInstances, reviewerRows, type ReviewSource } from './analytics-aggregation';

function requirement(name: string, decision: RequirementReviewDto['decision'], actor?: [string, string], at?: string): RequirementReviewDto {
  return { path: 'changes/c/specs/review/spec.md', requirement: name, contentVersion: 1, contentHash: `hash-${name}`, decision,
    ...(actor ? { decidedBy: { subject: actor[0], displayName: actor[1] } } : {}), ...(at ? { decidedAt: new Date(at) } : {}) };
}

function change(changePath: string, requirements: RequirementReviewDto[]): ChangeReviewSummaryDto {
  return { changePath, name: changePath, status: 'IN_REVIEW', total: requirements.length, recorded: 0, approved: 0, rejected: 0,
    changesRequested: 0, pending: 0, capabilities: [], requirements };
}

function source(projectRef: string, reviews: ChangeReviewSummaryDto[], pullRequest?: number): ReviewSource {
  return { projectRef, kind: pullRequest ? 'pr' : 'baseline', repositoryId: 7, pullRequest, reviews };
}

describe('analytics aggregation', () => {
  it('SP-RV-0012 aggregates mixed outcomes into the five cards and 67% reviewed', () => {
    const totals = outcomeTotals(requirementInstances([source('p1', [change('changes/c', [
      requirement('a1', 'APPROVED'), requirement('a2', 'APPROVED'), requirement('r', 'REJECTED'),
      requirement('cr', 'CHANGES_REQUESTED'), requirement('p1', 'PENDING'), requirement('p2', 'PENDING'),
    ])])]));

    expect([totals.approved, totals.pending, totals.needAction, totals.reviewed, totals.total]).toEqual([2, 2, 2, 4, 6]);
    expect([totals.rejected, totals.changesRequested]).toEqual([1, 1]);
    expect(totals.reviewedPercent).toBe(67);
  });

  it('SP-RV-0012 counts identical text in separate projects, changes and PRs independently and an exact duplicate once', () => {
    const same = requirement('Same text', 'APPROVED');
    const instances = requirementInstances([
      source('p1', [change('changes/c', [same, same]), change('changes/d', [same])]),
      source('p2', [change('changes/c', [same])]),
      source('p1', [change('changes/c', [same])], 12),
      source('p1', [change('changes/c', [same])], 13),
      source('p1', [change('changes/c', [same])], 13),
    ]);

    expect(instances).toHaveLength(5);
  });

  it('SP-RV-0012 counts only the returned current outcome for replaced and changed-content requirements', () => {
    const totals = outcomeTotals(requirementInstances([source('p1', [change('changes/c', [
      requirement('replaced', 'REJECTED', ['s2', 'Bo'], '2026-10-02T00:00:00Z'),
      { ...requirement('edited', 'PENDING'), contentHash: 'new-hash' },
    ])])]));

    expect(totals).toMatchObject({ rejected: 1, approved: 0, pending: 1, reviewed: 1, total: 2 });
  });

  it('SP-RV-0012 reports zero totals and 0% for an empty source set', () => {
    expect(outcomeTotals(requirementInstances([source('p1', [])]))).toEqual({
      approved: 0, rejected: 0, changesRequested: 0, pending: 0, needAction: 0, reviewed: 0, total: 0, reviewedPercent: 0,
    });
  });

  it('SP-RV-0013 credits a replaced decision only to the current reviewer', () => {
    const rows = reviewerRows(requirementInstances([source('p1', [change('changes/c', [
      requirement('r1', 'APPROVED', ['s2', 'Bo'], '2026-10-02T00:00:00Z'),
    ])])]));

    expect(rows.map(row => [row.name, row.total])).toEqual([['Bo', 1]]);
  });

  it('SP-RV-0013 keeps identical display names apart, groups missing actors and excludes pending', () => {
    const rows = reviewerRows(requirementInstances([source('p1', [change('changes/c', [
      requirement('a', 'APPROVED', ['s1', 'Alex'], '2026-10-01T00:00:00Z'),
      requirement('b', 'REJECTED', ['s2', 'Alex'], '2026-10-01T00:00:00Z'),
      requirement('c', 'CHANGES_REQUESTED', ['s2', 'Alex'], '2026-10-02T00:00:00Z'),
      requirement('d', 'APPROVED'),
      requirement('e', 'PENDING', ['s3', 'Pat']),
    ])])]));

    expect(rows.map(row => [row.name, row.approved, row.rejected, row.changesRequested, row.total, row.scale])).toEqual([
      ['Alex', 0, 1, 1, 2, 100], ['Alex', 1, 0, 0, 1, 50], ['Unattributed', 1, 0, 0, 1, 50],
    ]);
  });

  it('SP-RV-0013 names a reviewer from their most recent current decision with deterministic ties', () => {
    const rows = reviewerRows(requirementInstances([source('p1', [change('changes/c', [
      requirement('a', 'APPROVED', ['s1', 'Old name'], '2026-10-01T00:00:00Z'),
      requirement('b', 'APPROVED', ['s1', 'New name'], '2026-10-03T00:00:00Z'),
      requirement('c', 'APPROVED', ['s2', 'Zed'], '2026-10-03T00:00:00Z'),
      requirement('d', 'APPROVED', ['s2', 'Ann'], '2026-10-03T00:00:00Z'),
    ])])]));

    expect(rows.map(row => row.name)).toEqual(['Ann', 'New name']);
  });

  it('SP-RV-0013 returns no rows, not invalid bars, when nothing is decided', () => {
    expect(reviewerRows(requirementInstances([source('p1', [change('changes/c', [requirement('p', 'PENDING')])])]))).toEqual([]);
    expect(reviewerRows([])).toEqual([]);
  });
});
