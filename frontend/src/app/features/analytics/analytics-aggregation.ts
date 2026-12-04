import type { ChangeReviewSummaryDto, RequirementReviewDto } from '@core/api/generated';

/** One saved review source: a project's baseline commit or one open PR's saved head (SP-RV-0011). */
export interface ReviewSource {
  readonly projectRef: string;
  readonly kind: 'baseline' | 'pr';
  readonly repositoryId: number;
  readonly pullRequest?: number;
  readonly reviews: readonly ChangeReviewSummaryDto[];
}

export interface RequirementInstance {
  readonly key: string;
  readonly requirement: RequirementReviewDto;
}

export interface OutcomeTotals {
  readonly approved: number;
  readonly rejected: number;
  readonly changesRequested: number;
  readonly pending: number;
  readonly needAction: number;
  readonly reviewed: number;
  readonly total: number;
  readonly reviewedPercent: number;
}

export interface ReviewerRow {
  readonly key: string;
  readonly name: string;
  readonly approved: number;
  readonly rejected: number;
  readonly changesRequested: number;
  readonly total: number;
  /** Bar length relative to the largest row, 0–100. */
  readonly scale: number;
}

/** Current requirement instances, scoped so identical text in other projects, changes or PRs stays separate (SP-RV-0012). */
export function requirementInstances(sources: readonly ReviewSource[]): RequirementInstance[] {
  const instances = new Map<string, RequirementInstance>();
  for (const source of sources) {
    for (const review of source.reviews) {
      for (const requirement of review.requirements) {
        const key = JSON.stringify([source.projectRef, source.kind, source.repositoryId, source.pullRequest ?? null,
          review.changePath, requirement.path, requirement.requirement, requirement.contentHash]);
        if (!instances.has(key)) instances.set(key, { key, requirement });
      }
    }
  }
  return [...instances.values()];
}

export function outcomeTotals(instances: readonly RequirementInstance[]): OutcomeTotals {
  const count = (decision: RequirementReviewDto['decision']) => instances.filter(item => item.requirement.decision === decision).length;
  const approved = count('APPROVED'), rejected = count('REJECTED'), changesRequested = count('CHANGES_REQUESTED'), pending = count('PENDING');
  const reviewed = approved + rejected + changesRequested, total = instances.length;
  return { approved, rejected, changesRequested, pending, needAction: rejected + changesRequested, reviewed, total,
    reviewedPercent: total ? Math.round(100 * reviewed / total) : 0 };
}

export const UNATTRIBUTED = 'Unattributed';

/** Credits each nonpending instance to its current actor only, so a replaced decision moves credit (SP-RV-0013). */
export function reviewerRows(instances: readonly RequirementInstance[]): ReviewerRow[] {
  const rows = new Map<string, { name: string; nameAt: number; approved: number; rejected: number; changesRequested: number }>();
  for (const { requirement } of instances) {
    if (requirement.decision === 'PENDING') continue;
    const actor = requirement.decidedBy;
    const key = actor?.subject ? `s:${actor.subject}` : 'unattributed';
    const name = actor?.subject ? actor.displayName || UNATTRIBUTED : UNATTRIBUTED;
    const at = requirement.decidedAt?.getTime() ?? Number.NEGATIVE_INFINITY;
    const row = rows.get(key) ?? { name, nameAt: at, approved: 0, rejected: 0, changesRequested: 0 };
    // Name from the most recent current decision; equal times keep the lexically first name.
    if (at > row.nameAt || (at === row.nameAt && name.localeCompare(row.name) < 0)) { row.name = name; row.nameAt = at; }
    if (requirement.decision === 'APPROVED') row.approved++;
    else if (requirement.decision === 'REJECTED') row.rejected++;
    else row.changesRequested++;
    rows.set(key, row);
  }
  const totals = [...rows].map(([key, row]) => ({ key, name: row.name, approved: row.approved, rejected: row.rejected,
    changesRequested: row.changesRequested, total: row.approved + row.rejected + row.changesRequested }));
  const max = Math.max(1, ...totals.map(row => row.total));
  return totals.map(row => ({ ...row, scale: Math.round(100 * row.total / max) }))
    .sort((a, b) => b.total - a.total || a.name.localeCompare(b.name) || (a.key < b.key ? -1 : a.key > b.key ? 1 : 0));
}
