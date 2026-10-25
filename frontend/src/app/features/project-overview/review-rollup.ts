import type { ChangeReviewSummaryDto } from '@core/api/generated';

export type ReviewCounts = Pick<ChangeReviewSummaryDto, 'total' | 'approved' | 'rejected' | 'changesRequested' | 'pending'>;
export type ReviewRollup = 'REJECTED' | 'CHANGES_REQUESTED' | 'APPROVED' | 'NOT_REVIEWED' | 'IN_REVIEW';

export const rollupLabels: Readonly<Record<ReviewRollup, string>> = { REJECTED: 'Rejected', CHANGES_REQUESTED: 'Changes requested', APPROVED: 'Approved', NOT_REVIEWED: 'Not reviewed', IN_REVIEW: 'In review' };
export const rollupTones: Readonly<Record<ReviewRollup, 'neutral' | 'added' | 'modified' | 'removed' | 'count'>> = { REJECTED: 'removed', CHANGES_REQUESTED: 'modified', APPROVED: 'added', NOT_REVIEWED: 'neutral', IN_REVIEW: 'count' };

/** SP-RV-0029: the first matching state wins, so a blocked spec never reads as merely in review. */
export function reviewRollup(counts: ReviewCounts): ReviewRollup {
  if (counts.rejected) return 'REJECTED';
  if (counts.changesRequested) return 'CHANGES_REQUESTED';
  if (counts.total && counts.approved === counts.total) return 'APPROVED';
  return counts.approved ? 'IN_REVIEW' : 'NOT_REVIEWED';
}

export function sumCounts(items: readonly ReviewCounts[]): ReviewCounts {
  return items.reduce((sum, item) => ({ total: sum.total + item.total, approved: sum.approved + item.approved, rejected: sum.rejected + item.rejected,
    changesRequested: sum.changesRequested + item.changesRequested, pending: sum.pending + item.pending }), { total: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 0 });
}
