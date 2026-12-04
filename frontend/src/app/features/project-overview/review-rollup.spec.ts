import { describe, expect, it } from 'vitest';
import { reviewRollup, sumCounts, type ReviewCounts } from './review-rollup';

const counts = (approved: number, changesRequested: number, rejected: number, pending: number): ReviewCounts =>
  ({ total: approved + changesRequested + rejected + pending, approved, changesRequested, rejected, pending });

describe('reviewRollup (SP-RV-0029)', () => {
  it.each([
    ['REJECTED', counts(5, 1, 1, 3)],
    ['CHANGES_REQUESTED', counts(14, 2, 0, 4)],
    ['APPROVED', counts(3, 0, 0, 0)],
    ['IN_REVIEW', counts(1, 0, 0, 2)],
    ['NOT_REVIEWED', counts(0, 0, 0, 4)],
    ['NOT_REVIEWED', counts(0, 0, 0, 0)],
  ])('rolls up to %s', (expected, value) => expect(reviewRollup(value)).toBe(expected));

  it('sums capability counts into a domain', () => {
    const domain = sumCounts([counts(1, 0, 0, 0), counts(0, 0, 1, 3)]);
    expect(domain).toEqual(counts(1, 0, 1, 3));
    expect(reviewRollup(domain)).toBe('REJECTED');
  });
});
