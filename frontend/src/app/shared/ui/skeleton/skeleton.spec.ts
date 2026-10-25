import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Skeleton } from './skeleton';

@Component({ standalone: true, imports: [Skeleton], template: '<ds-skeleton /><ds-skeleton [lines]="1" width="4ch" />' })
class Host {}

describe('Skeleton', () => {
  it('draws decorative placeholder lines', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const [text, value] = [...(fixture.nativeElement as HTMLElement).querySelectorAll('ds-skeleton')];

    expect(text.getAttribute('aria-hidden')).toBe('true');
    expect([...text.querySelectorAll<HTMLElement>('.bar')].map(bar => bar.style.width)).toEqual(['100%', '88%', '60%']);
    expect([...value.querySelectorAll<HTMLElement>('.bar')].map(bar => bar.style.width)).toEqual(['4ch']);
  });
});
