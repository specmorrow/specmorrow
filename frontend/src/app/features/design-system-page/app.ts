import { Component, signal } from '@angular/core';
import { DsButton } from '@shared/ui/button/button';
import { Badge } from '@shared/ui/badge/badge';
import { DataCollection, type DataCellSelection, type DataColumn, type DataRow } from '@shared/ui/data-collection/data-collection';
import { VersionsPanel, type ArchivedVersion } from '@shared/ui/versions-panel/versions-panel';
import { LeftMenu, type MenuGroup, type MenuItem } from '@shared/ui/left-menu/left-menu';
import { CheckMark } from '@shared/ui/check-mark/check-mark';
import { Loading } from '@shared/ui/spinner/loading';
import { Skeleton } from '@shared/ui/skeleton/skeleton';
import { Panel } from '@shared/ui/panel/panel';
import { Avatars } from '@shared/ui/avatars/avatars';
import { SegmentedControl, type SegmentedOption } from '@shared/ui/segmented-control/segmented-control';
import { Stat, Stats } from '@shared/ui/stat/stat';
import { DsInput } from '@shared/ui/text-field/text-field';
import { Tabs, type Tab } from '@shared/ui/tabs/tabs';
import { Alert } from '@shared/ui/alert/alert';
import { Dialog } from '@shared/ui/dialog/dialog';
import { TextDiff, type TextDiffView } from '@shared/ui/text-diff/text-diff';
import { DecisionBar } from '@shared/ui/decision-bar/decision-bar';

@Component({
  selector: 'app-design-system-page',
  standalone: true,
  imports: [DsButton, Badge, DataCollection, VersionsPanel, LeftMenu, CheckMark, Panel, Avatars, SegmentedControl, Stat, Stats, DsInput, Tabs, Alert, Dialog, TextDiff, DecisionBar, Loading, Skeleton],
  templateUrl: './app.html',
  styleUrl: './app.css',
})
export class DesignSystemPage {
  protected readonly colors = [
    ['Canvas', '--ds-color-canvas'],
    ['Surface', '--ds-color-surface'],
    ['Text', '--ds-color-text'],
    ['Muted', '--ds-color-muted'],
    ['Border', '--ds-color-border'],
    ['Brand', '--ds-color-brand'],
    ['Brand soft', '--ds-color-brand-soft'],
    ['Success', '--ds-color-success'],
    ['Success soft', '--ds-color-success-soft'],
    ['Danger', '--ds-color-danger'],
    ['Focus', '--ds-color-focus'],
  ];
  protected readonly spaces = [1, 2, 3, 4, 6, 8, 12];
  protected readonly message = signal('Select an enabled example to check its behavior.');
  protected readonly dataColumns: DataColumn[] = [
    { key: 'capability', label: 'Capability', width: '28%' },
    { key: 'requirements', label: 'Req.', width: '9%' },
    { key: 'scenarios', label: 'Scen.', width: '10%' },
    { key: 'archive', label: 'Last imported archive', width: '38%', appearance: 'code', action: true },
    { key: 'open', label: 'Open', width: '15%', appearance: 'count', action: true },
  ];
  protected readonly dataRows: DataRow[] = [
    { id: 'medical-product', cells: { capability: 'adm/medical-product', requirements: 10, scenarios: 36, archive: null, open: null } },
    { id: 'organisation', cells: { capability: 'adm/organisation', requirements: 17, scenarios: 53, archive: 'benefit-balance-currency-conversion', open: null } },
    { id: 'commission', cells: { capability: 'bil/commission', requirements: 10, scenarios: 16, archive: null, open: '2 changes' } },
    { id: 'premium-calculation', cells: { capability: 'bil/premium-calculation', requirements: 29, scenarios: 84, archive: 'premium-recalculation-triggers', open: '3 changes' } },
    { id: 'claim', cells: { capability: 'clm/claim', requirements: 33, scenarios: 129, archive: 'benefit-balance-currency-conversion', open: '5 changes' }, searchText: 'claims adjudication' },
    { id: 'case', cells: { capability: 'clm/case', requirements: 23, scenarios: 73, archive: 'case-recurrence-chain', open: null } },
    { id: 'pre-authorization', cells: { capability: 'clm/pre-authorization', requirements: 22, scenarios: 81, archive: 'override-reason-and-four-eyes', open: '1 change' } },
  ];
  protected readonly showAllSpecs = signal(false);
  protected readonly loadingExample = signal(false);
  protected readonly selectedCapability = signal('Select a capability to check the row action.');
  protected readonly versions: ArchivedVersion[] = [
    { id: 'renewal', date: '2026-10-09', name: 'renewal-beneficiary-carry-forward', href: '#versions-history-example', modified: 2 },
    { id: 'recalculation', date: '2026-10-09', name: 'premium-recalculation-triggers', added: 2, modified: 1 },
    { id: 'family-rating', date: '2026-10-09', name: 'family-rating-by-position', added: 2, modified: 1 },
  ];
  protected readonly selectedVersion = signal('Select an archived version or open its history.');
  protected readonly menuGroups: MenuGroup[] = [
    { label: 'Project', items: [
      { id: 'overview', label: 'Overview', icon: 'home' },
      { id: 'specs', label: 'Specs', icon: 'specs', count: 12 },
      { id: 'changes', label: 'Changes', icon: 'changes', count: 3 },
      { id: 'archive', label: 'Archive', icon: 'archive', count: 0 },
    ] },
    { label: 'Workspace', items: [
      { id: 'reviews', label: 'My reviews', icon: 'reviews' },
      { id: 'analytics', label: 'Analytics', icon: 'analytics' },
      { id: 'settings', label: 'Settings', icon: 'settings' },
    ] },
  ];
  protected readonly activeMenuItem = signal('overview');
  protected readonly dialogOpen = signal(false);
  protected readonly diffView = signal<TextDiffView>('split');
  protected readonly diffViews: SegmentedOption<TextDiffView>[] = [{ value: 'split', label: 'Side by side' }, { value: 'unified', label: 'Unified' }, { value: 'rendered', label: 'Rendered' }];
  protected readonly diffBefore = 'A premium SHALL be charged for the full period.\nThe rate card SHALL set the term.';
  protected readonly diffAfter = 'A premium SHALL be pro-rated over the covered period.\nThe rate card SHALL set the term.';
  protected readonly segmentedOptions = [{ value: 'split', label: 'Side by side' }, { value: 'unified', label: 'Unified' }, { value: 'rendered', label: 'Rendered' }];
  protected readonly segmentedValue = signal('split');
  protected readonly iconSegmentedOptions: SegmentedOption<string>[] = [{ value: 'all', label: 'All', icon: 'list', count: 12 }, { value: 'pending', label: 'Needs a decision', icon: 'clock', count: 7 },
    { value: 'changes', label: 'Changes requested', icon: 'pencil', count: 3 }, { value: 'rejected', label: 'Rejected', icon: 'cross', count: 2 }];
  protected readonly iconSegmentedValue = signal('all');

  protected select(message: string): void {
    this.message.set(message);
  }

  protected selectCapability(row: DataRow): void {
    this.selectedCapability.set(`${row.cells['capability']} selected.`);
  }

  protected selectDataCell(selection: DataCellSelection): void {
    this.selectedCapability.set(`${selection.column.label} for ${selection.row.cells['capability']} selected.`);
  }

  protected selectVersion(version: ArchivedVersion): void {
    this.selectedVersion.set(`${version.name} selected.`);
  }

  protected selectMenuItem(item: MenuItem): void {
    this.activeMenuItem.set(item.id);
  }

  protected readonly demoTabs: Tab[] = [{ id: 'demo-overview', label: 'Overview' }, { id: 'demo-history', label: 'History' }, { id: 'demo-settings', label: 'Settings' }];
  protected readonly iconTabs: Tab[] = [{ id: 'demo-specs', label: 'Specs', icon: 'specs', count: 103 }, { id: 'demo-changes', label: 'Changes', icon: 'changes', count: 4 }];
  protected readonly iconTab = signal('demo-specs');
  protected readonly demoTab = signal('demo-overview');
}
