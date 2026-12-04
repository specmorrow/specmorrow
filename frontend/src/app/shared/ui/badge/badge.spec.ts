import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Badge } from './badge';

@Component({
  standalone: true,
  imports: [Badge],
  template: `<ds-badge>Draft</ds-badge><ds-badge variant="count">3 changes</ds-badge><ds-badge variant="added">+2 added</ds-badge><ds-badge variant="modified">~1 modified</ds-badge><ds-badge variant="removed">−1 removed</ds-badge>`,
})
class Host {}

describe('Badge', () => {
  it('projects labels and applies the requested variant', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const badges = [...(fixture.nativeElement as HTMLElement).querySelectorAll('ds-badge')];

    expect(badges.map(badge => badge.textContent?.trim())).toEqual(['Draft', '3 changes', '+2 added', '~1 modified', '−1 removed']);
    expect(badges[0].className).toBe('');
    expect(badges.slice(1).map(badge => badge.className)).toEqual([
      'ds-badge--count', 'ds-badge--added', 'ds-badge--modified', 'ds-badge--removed',
    ]);
  });
});
