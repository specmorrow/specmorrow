import { NgTemplateOutlet } from '@angular/common';
import { Component, TemplateRef, contentChild, input, output } from '@angular/core';
import { Badge } from '../badge/badge';
import { Panel } from '../panel/panel';
import { Skeleton } from '../skeleton/skeleton';

export interface ArchivedVersion {
  id: string;
  date: string;
  name: string;
  href?: string;
  added?: number;
  modified?: number;
  removed?: number;
  /** Text of the entry's action; defaults to opening the archived review. */
  action?: string;
}

@Component({
  selector: 'ds-versions-panel',
  standalone: true,
  imports: [NgTemplateOutlet, Badge, Panel, Skeleton],
  templateUrl: './versions-panel.html',
  styleUrl: './versions-panel.css',
  host: { '[attr.aria-busy]': 'loading() || null' },
})
export class VersionsPanel {
  readonly heading = input('Versions');
  readonly description = input('Current baseline and archived changes that shaped this spec.');
  readonly emptyText = input('No archived changes recorded for this spec.');
  readonly currentLabel = input('Current baseline');
  readonly baselineHash = input('');
  readonly importedAt = input('');
  readonly importedPrefix = input('Imported ');
  readonly showFooter = input(true);
  /** Optional content under each entry, given the entry as {@code $implicit}. */
  readonly versionDetail = contentChild<TemplateRef<{ $implicit: ArchivedVersion }>>('versionDetail');
  readonly versions = input<readonly ArchivedVersion[]>([]);
  /** Shows placeholder entries instead of the versions while they load. */
  readonly loading = input(false);
  readonly auditHref = input('#spec-audit');
  readonly versionSelected = output<ArchivedVersion>();
  readonly historySelected = output<void>();
}
