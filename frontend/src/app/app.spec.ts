import { TestBed } from '@angular/core/testing';
import { App } from './app';

describe('application pages', () => {
  it('shows the landing page at the root path', async () => {
    const fixture = TestBed.createComponent(App);
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('#page-title')?.textContent).toContain('Make the change');
    expect(fixture.nativeElement.querySelector('.auth-intro')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('.auth-footer')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('a[href="/design-system"]')?.textContent).toContain('Design system');
  });
});
