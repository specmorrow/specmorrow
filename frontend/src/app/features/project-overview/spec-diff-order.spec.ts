import { describe, expect, it } from 'vitest';
import { deltaRequirements, requirementSections, sameDayPrior } from './spec-diff';

const delta = (operation: 'ADDED' | 'MODIFIED' | 'REMOVED', text: string) =>
  deltaRequirements(`## ${operation} Requirements\n### Requirement: Display\n${text}`)[0];
const baseline = (text: string) => requirementSections(`### Requirement: Display\n${text}`)[0];

describe('sameDayPrior (SP-RV-0006)', () => {
  const add = delta('ADDED', 'Added text.'), filter = delta('MODIFIED', 'Filter text.'), match = delta('MODIFIED', 'Final text.');

  it('ADDED comes before a same-day MODIFIED of the same heading', () => {
    expect(sameDayPrior(match, [add], baseline('Final text.'), false)?.section?.body).toBe('Added text.');
    expect(sameDayPrior(add, [match], baseline('Final text.'), false)).toEqual({ first: true });
  });

  it('the change matching the baseline came last, ordering two same-day MODIFIEDs', () => {
    expect(sameDayPrior(match, [add, filter], baseline('Final text.'), false)?.section?.body).toBe('Filter text.');
    expect(sameDayPrior(filter, [add, match], baseline('Final text.'), false)?.section?.body).toBe('Added text.');
  });

  it('leaves the order unproven when the baseline matches none or a later archive touched the heading', () => {
    expect(sameDayPrior(match, [add, filter], baseline('Edited outside OpenSpec.'), false)).toBeUndefined();
    expect(sameDayPrior(match, [add, filter], baseline('Final text.'), true)).toBeUndefined();
    expect(sameDayPrior(match, [delta('ADDED', 'Another.'), add], baseline('Final text.'), false)).toBeUndefined();
  });

  it('a change with no same-day deltas is first', () => {
    expect(sameDayPrior(match, [], undefined, false)).toEqual({ first: true });
  });
});
