import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Loading } from './loading';
import { Spinner } from './spinner';

@Component({
  standalone: true,
  imports: [Loading, Spinner],
  template: `<ds-spinner />@if (project()) { <ds-loading label="Loading project…" /> }@if (members()) { <ds-loading label="Loading members…" /> }`,
})
class Host {
  readonly project = signal(false);
  readonly members = signal(false);
}

describe('Spinner', () => {
  it('shows a popup while loading regions are rendered and hides it after', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const spinner = (fixture.nativeElement as HTMLElement).querySelector('ds-spinner')!;
    expect(spinner.getAttribute('role')).toBe('status');
    expect(spinner.textContent?.trim()).toBe('');

    fixture.componentInstance.project.set(true);
    await fixture.whenStable();
    expect(spinner.textContent?.trim()).toBe('Loading project…');
    expect(spinner.querySelector('.ds-spinner__ring')?.getAttribute('aria-hidden')).toBe('true');

    fixture.componentInstance.members.set(true);
    await fixture.whenStable();
    expect(spinner.textContent?.trim()).toBe('Loading project… (+1 more)');

    fixture.componentInstance.project.set(false);
    fixture.componentInstance.members.set(false);
    await fixture.whenStable();
    expect(spinner.textContent?.trim()).toBe('');
  });
});
