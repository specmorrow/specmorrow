import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { VersionsPanel, type ArchivedVersion } from './versions-panel';

@Component({
  standalone: true,
  imports: [VersionsPanel],
  template: `<ds-versions-panel baselineHash="35de2d2" importedAt="Oct 14, 2026, 4:00 PM" [versions]="versions" auditHref="#audit" (versionSelected)="selected = $event" (historySelected)="historyClicks = historyClicks + 1" />`,
})
class Host {
  versions: ArchivedVersion[] = [
    { id: 'linked', date: '2026-10-09', name: 'renewal-beneficiary-carry-forward', href: '#review', modified: 2 },
    { id: 'local', date: '2026-10-05', name: 'family-size-derived-not-entered', added: 2, removed: 1 },
  ];
  selected?: ArchivedVersion;
  historyClicks = 0;
}

@Component({
  standalone: true,
  imports: [VersionsPanel],
  template: `<ds-versions-panel description="Current text." currentLabel="Text v2 · current" emptyText="No earlier versions." [showFooter]="false" [versions]="versions">
    <span dsVersionsCurrent class="extra">PR #161</span>
    <ng-template #versionDetail let-version><em>detail {{ version.id }}</em></ng-template>
    <button class="more">More</button>
  </ds-versions-panel>`,
})
class RequirementHost {
  versions: ArchivedVersion[] = [{ id: '1', date: '2026-09-04 · Text v1', name: 'Initial version', action: '' }];
}

describe('VersionsPanel', () => {
  it('takes a requirement heading, current content, entry details and extra content without the spec footer', async () => {
    const fixture = TestBed.createComponent(RequirementHost);
    await fixture.whenStable();
    const panel = fixture.nativeElement as HTMLElement;

    expect(panel.querySelector('.panel-heading p')?.textContent).toBe('Current text.');
    expect(panel.querySelector('.current-version')?.textContent).toContain('Text v2 · current');
    expect(panel.querySelector('.current-version .extra')?.textContent).toBe('PR #161');
    expect(panel.querySelector('.current-version code')).toBeNull();
    expect(panel.querySelector('.version-detail em')?.textContent).toBe('detail 1');
    expect(panel.querySelector('.version-entry .version-heading span')?.textContent).toBe('');
    expect(panel.querySelector('.more')).not.toBeNull();
    expect(panel.querySelector('.panel-footer')).toBeNull();
  });

  it('renders the baseline, linked and selectable archives, counts, and footer actions', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const panel = fixture.nativeElement as HTMLElement;

    expect(panel.querySelector('ds-panel section.panel')).not.toBeNull();
    expect(panel.querySelector('h2')?.textContent).toBe('Versions');
    expect(panel.querySelector('.current-version code')?.textContent).toBe('35de2d2');
    expect(panel.querySelector('.current-version small')?.textContent).toContain('Oct 14, 2026, 4:00 PM');
    expect(panel.querySelector('.version-entry[href="#review"]')?.textContent).toContain('renewal-beneficiary-carry-forward');
    expect(panel.querySelector('ds-badge.ds-badge--modified')?.textContent).toContain('~2 modified');
    expect(panel.querySelector('ds-badge.ds-badge--added')?.textContent).toContain('+2 added');
    expect(panel.querySelector('ds-badge.ds-badge--removed')?.textContent).toContain('−1 removed');
    expect(panel.querySelector('.panel-footer a')?.getAttribute('href')).toBe('#audit');

    panel.querySelector('.version-entry[type="button"]')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    expect(fixture.componentInstance.selected).toBe(fixture.componentInstance.versions[1]);
    panel.querySelector('.panel-footer button')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    expect(fixture.componentInstance.historyClicks).toBe(1);
  });

  it('keeps the current baseline and footer when no archives exist', async () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.versions = [];
    fixture.changeDetectorRef.detectChanges();
    await fixture.whenStable();
    const panel = fixture.nativeElement as HTMLElement;

    expect(panel.querySelectorAll('.version-entry')).toHaveLength(0);
    expect(panel.textContent).toContain('No archived changes recorded for this spec.');
    expect(panel.querySelector('.current-version')).not.toBeNull();
    expect(panel.querySelector('.panel-footer')).not.toBeNull();
  });
});
