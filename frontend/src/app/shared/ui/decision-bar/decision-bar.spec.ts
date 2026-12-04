import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { DecisionBar } from './decision-bar';

@Component({
  standalone: true,
  imports: [DecisionBar],
  template: `<ds-decision-bar [counts]="{ approved: 14, changesRequested: 2, rejected: 0, pending: 4 }" />`,
})
class Host {}

describe('DecisionBar', () => {
  it('announces every count and draws only non-empty segments in proportion', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('[role="img"]')?.getAttribute('aria-label')).toBe('14 approved, 2 changes requested, 0 rejected, 4 pending');
    const parts = [...element.querySelectorAll<HTMLElement>('.part')];
    expect(parts.map(part => [part.dataset['kind'], part.style.flexGrow])).toEqual([['approved', '14'], ['changes', '2'], ['pending', '4']]);
  });
});
