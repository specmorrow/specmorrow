import { ChangeDetectorRef, Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { DataCollection, type DataCellSelection, type DataColumn, type DataRow } from './data-collection';

@Component({
  standalone: true,
  imports: [DataCollection],
  template: `<ds-data-collection label="Baseline specs" [columns]="columns" [rows]="rows" [filterable]="true" filterPlaceholder="Filter capabilities" [maxRows]="maxRows" footerActionLabel="All specs →" [selectable]="true" emptyMessage="No specs yet." (rowSelected)="selected = $event" (cellSelected)="selectedCell = $event" (footerAction)="footerClicks = footerClicks + 1" />`,
})
class Host {
  columns: DataColumn[] = [
    { key: 'name', label: 'Capability' },
    { key: 'requirements', label: 'Req.' },
    { key: 'scenarios', label: 'Scen.' },
    { key: 'archive', label: 'Last imported archive', appearance: 'code', action: true },
    { key: 'open', label: 'Open', appearance: 'count', action: true },
  ];
  rows: DataRow[] = [
    { id: 'project', cells: { name: 'adm/project', requirements: 12, scenarios: 28, archive: null, open: null } },
    { id: 'reviews', cells: { name: 'bil/reviews', requirements: 8, scenarios: 19, archive: 'review-baseline', open: '2 changes' }, searchText: 'Approval workflow' },
    { id: 'identity', cells: { name: 'clm/identity', requirements: 6, scenarios: 14, archive: null, open: null } },
  ];
  maxRows: number | null = 2;
  selected?: DataRow;
  selectedCell?: DataCellSelection;
  footerClicks = 0;
}

describe('DataCollection', () => {
  it('renders the screenshot panel structure, cell treatments, and actions', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;

    expect(element.querySelector('.panel-header h2')?.textContent).toBe('Baseline specs');
    expect(element.querySelector('.panel-header input')?.getAttribute('placeholder')).toBe('Filter capabilities');
    expect(element.querySelector('caption')?.textContent).toBe('Baseline specs');
    expect([...element.querySelectorAll('thead th')].map(cell => cell.textContent?.trim())).toEqual(['Capability', 'Req.', 'Scen.', 'Last imported archive', 'Open']);
    expect(element.querySelectorAll('tbody tr')).toHaveLength(2);
    expect(element.querySelector('tbody th[scope="row"] button')?.textContent).toBe('adm/project');
    expect(element.querySelector('tbody .code')?.textContent?.trim()).toBe('review-baseline');
    expect(element.querySelector('tbody button ds-badge.ds-badge--count')?.textContent).toBe('2 changes');
    expect(element.querySelector('.panel-footer')?.textContent).toContain('Showing 2 of 3');

    element.querySelector('tbody th button')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    expect(fixture.componentInstance.selected).toBe(fixture.componentInstance.rows[0]);
    element.querySelector('tbody button ds-badge.ds-badge--count')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    expect(fixture.componentInstance.selectedCell?.column.key).toBe('open');
    expect(fixture.componentInstance.selectedCell?.row).toBe(fixture.componentInstance.rows[1]);
    element.querySelector('.panel-footer button')?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    expect(fixture.componentInstance.footerClicks).toBe(1);
  });

  it('renders a non-action count as a badge without a button', async () => {
    const fixture = TestBed.createComponent(Host);
    fixture.componentInstance.columns[4] = { key: 'open', label: 'Open', appearance: 'count' };
    fixture.changeDetectorRef.detectChanges();
    await fixture.whenStable();

    const badge = (fixture.nativeElement as HTMLElement).querySelector('tbody td ds-badge.ds-badge--count');
    expect(badge?.textContent).toBe('2 changes');
    expect(badge?.closest('button')).toBeNull();
  });

  it('filters full data before limiting the preview and distinguishes no matches', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const element = fixture.nativeElement as HTMLElement;
    const search = element.querySelector('input[type="search"]') as HTMLInputElement;
    expect(search.labels?.[0]?.textContent).toContain('Filter Baseline specs');

    search.value = '  APPROVAL ';
    search.dispatchEvent(new Event('input', { bubbles: true }));
    await fixture.whenStable();
    expect(element.querySelectorAll('tbody tr')).toHaveLength(1);
    expect(element.querySelector('tbody th')?.textContent).toContain('bil/reviews');
    expect(element.querySelector('.panel-footer')?.textContent).toContain('Showing 1 of 1');

    search.value = 'missing';
    search.dispatchEvent(new Event('input', { bubbles: true }));
    await fixture.whenStable();
    expect(element.querySelector('table')).toBeNull();
    expect(element.textContent).toContain('No matching items.');
    expect(element.querySelector('input[type="search"]')).not.toBeNull();
    expect(element.querySelector('.panel-footer')?.textContent).toContain('Showing 0 of 0');

    fixture.componentInstance.rows = [];
    fixture.debugElement.injector.get(ChangeDetectorRef).markForCheck();
    await fixture.whenStable();
    expect(element.textContent).toContain('No specs yet.');
  });
});
