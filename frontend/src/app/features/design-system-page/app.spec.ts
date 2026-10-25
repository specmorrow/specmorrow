import { TestBed } from '@angular/core/testing';
import { DesignSystemPage } from './app';

describe('design-system reference', () => {
  it('shows shared styles and activates an enabled example', async () => {
    const fixture = TestBed.createComponent(DesignSystemPage);
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;

    expect(page.querySelector('#colors-title')?.textContent).toContain('Colors');
    expect(page.textContent).toContain('--ds-color-brand');
    expect(page.querySelector('#buttons-title')?.textContent).toContain('Button');
    expect(page.querySelector('#data-title')?.textContent).toContain('Data collection');
    expect(page.querySelector('#panel-title')?.textContent).toContain('Panel');
    expect(page.querySelector('ds-panel.panel-example')?.textContent).toContain('Review summary');
    expect([...page.querySelectorAll('.badge-example ds-badge')].map(badge => badge.textContent?.trim())).toEqual([
      'Draft', '3 changes', '+2 added', '~1 modified', '−1 removed',
    ]);
    expect(page.querySelector('#stats-title')?.textContent).toContain('Stat tiles');
    expect(page.querySelectorAll('ds-stats ds-stat')).toHaveLength(12);
    expect(page.querySelectorAll('ds-stat[aria-busy="true"]')).toHaveLength(4);
    expect(page.querySelector('ds-stat .stat-value--added')?.textContent).toBe('+2');
    expect(page.querySelector('ds-data-collection .panel-header h2')?.textContent).toBe('Baseline specs');
    expect(page.querySelector('table caption')?.textContent).toBe('Baseline specs');
    expect(page.querySelectorAll('ds-data-collection:not([aria-busy]) table thead th')).toHaveLength(5);
    expect(page.querySelector('input[placeholder="Filter capabilities"]')).not.toBeNull();
    expect(page.querySelector('ds-data-collection footer')?.textContent).toContain('Showing 5 of 7');
    expect(page.querySelector('ds-data-collection button ds-badge.ds-badge--count')?.textContent).toBe('2 changes');
    expect(page.querySelector('#text-utilities-title')?.textContent).toBe('Text utilities');
    expect(page.querySelector('.text-utilities-example .ds-eyebrow')?.textContent).toBe('Requirement comparison');
    expect(page.querySelector('.text-utilities-example .ds-visually-hidden')?.textContent).toBe('Added: ');

    const create = [...page.querySelectorAll('button')].find(button => button.textContent?.includes('Create project'));
    create?.click();
    await fixture.whenStable();
    expect(page.querySelector('[role="status"]')?.textContent).toContain('Primary action selected.');

    page.querySelector('table tbody button')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await fixture.whenStable();
    expect(page.querySelectorAll('[role="status"]')[1]?.textContent).toContain('adm/medical-product selected.');

    page.querySelector('ds-data-collection footer button')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await fixture.whenStable();
    expect(page.querySelectorAll('ds-data-collection:not([aria-busy]) table tbody tr')).toHaveLength(7);
    expect(page.querySelector('ds-data-collection footer')?.textContent).toContain('Showing 7 of 7');
  });
});
