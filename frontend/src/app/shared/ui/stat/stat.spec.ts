import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Stat, Stats } from './stat';

@Component({
  standalone: true,
  imports: [Stat, Stats],
  template: `<ds-stats aria-label="Figures">
    <ds-stat value="12" label="Requirements" detail="40 scenarios" />
    <ds-stat layout="inline" tone="added" value="+2" label="Added requirements" />
    <ds-stat layout="inline" tone="modified" value="~1" label="Modified requirements" />
    <ds-stat layout="inline" tone="removed" [value]="0" label="Removed requirements" />
  </ds-stats>`,
})
class Host {}

describe('Stat', () => {
  it('renders value, label, optional detail, tone, and layout inside a stats grid', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;
    const stats = [...page.querySelectorAll('ds-stats > ds-stat')];

    expect(stats.map(stat => stat.textContent)).toEqual([
      '12Requirements40 scenarios', '+2Added requirements', '~1Modified requirements', '0Removed requirements',
    ]);
    expect(stats.map(stat => stat.querySelector('strong')?.className)).toEqual([
      'stat-value', 'stat-value stat-value--added', 'stat-value stat-value--modified', 'stat-value stat-value--removed',
    ]);
    expect(stats.map(stat => stat.querySelector('.stat')?.classList.contains('stat--inline'))).toEqual([false, true, true, true]);
    expect(stats[1].querySelector('small')).toBeNull();
  });
});
