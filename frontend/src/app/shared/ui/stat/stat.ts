import { Component, input } from '@angular/core';
import { Panel } from '../panel/panel';
import { Skeleton } from '../skeleton/skeleton';

@Component({
  selector: 'ds-stat',
  standalone: true,
  imports: [Panel, Skeleton],
  template: `<ds-panel><div class="stat" [class.stat--inline]="layout() === 'inline'">@if (loading()) {<ds-skeleton class="stat-value" [lines]="1" width="3ch" />} @else {<strong [class]="tone() ? 'stat-value stat-value--' + tone() : 'stat-value'">{{ value() }}</strong>}<span class="stat-label">{{ label() }}</span>@if (detail() && !loading()) {<small class="stat-detail">{{ detail() }}</small>}</div></ds-panel>`,
  styleUrl: './stat.css',
  host: { '[attr.aria-busy]': 'loading() || null' },
})
export class Stat {
  readonly value = input<string | number>('');
  /** Shows a placeholder value while the figure loads. */
  readonly loading = input(false);
  readonly label = input.required<string>();
  readonly detail = input<string>();
  readonly tone = input<'added' | 'modified' | 'removed'>();
  readonly layout = input<'stacked' | 'inline'>('stacked');
}

@Component({
  selector: 'ds-stats',
  standalone: true,
  template: '<ng-content />',
  styleUrl: './stats.css',
})
export class Stats {}
