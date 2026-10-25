import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { DataCollection } from '../data-collection/data-collection';
import { DecisionBar } from '../decision-bar/decision-bar';
import { Panel } from '../panel/panel';
import { Stat } from '../stat/stat';
import { VersionsPanel } from '../versions-panel/versions-panel';

@Component({
  standalone: true,
  imports: [DataCollection, DecisionBar, Panel, Stat, VersionsPanel],
  template: `
    <ds-data-collection label="Specs" [columns]="[{ key: 'name', label: 'Name' }, { key: 'count', label: 'Count' }]" [rows]="[]" [maxRows]="3" [filterable]="true" [loading]="true" />
    <ds-stat label="Requirements" [loading]="true" />
    <ds-versions-panel baselineHash="35de2d2" [loading]="true" />
    <ds-decision-bar [loading]="true" />
    <ds-panel [loading]="true"><p>Real content</p></ds-panel>`,
})
class Host {}

describe('Loading states', () => {
  it('show the empty version of each component while it loads', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const page = fixture.nativeElement as HTMLElement;

    const collection = page.querySelector('ds-data-collection')!;
    expect(collection.getAttribute('aria-busy')).toBe('true');
    expect([...collection.querySelectorAll('thead th')].map(th => th.textContent?.trim())).toEqual(['Name', 'Count']);
    expect(collection.querySelectorAll('tbody tr')).toHaveLength(3);
    expect(collection.querySelector('tbody ds-skeleton')).toBeTruthy();
    expect(collection.querySelector<HTMLInputElement>('input[type="search"]')?.disabled).toBe(true);
    expect(collection.textContent).not.toContain('No items to display.');
    expect(collection.querySelector('.panel-footer')).toBeNull();

    const stat = page.querySelector('ds-stat')!;
    expect(stat.textContent?.trim()).toBe('Requirements');
    expect(stat.querySelector('ds-skeleton')).toBeTruthy();

    const versions = page.querySelector('ds-versions-panel')!;
    expect(versions.textContent).not.toContain('35de2d2');
    expect(versions.textContent).not.toContain('No archived changes');
    expect(versions.querySelectorAll('.version-list ds-skeleton')).toHaveLength(3);

    expect(page.querySelector('ds-decision-bar .track')?.getAttribute('aria-label')).toBe('Loading decisions');
    expect(page.querySelector(':scope > ds-panel')?.textContent).not.toContain('Real content');
    expect(page.querySelector(':scope > ds-panel > section')?.getAttribute('aria-busy')).toBe('true');
  });
});
