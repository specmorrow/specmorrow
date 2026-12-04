import { Component, input } from '@angular/core';
import { Skeleton } from '../skeleton/skeleton';

@Component({
  selector: 'ds-panel',
  standalone: true,
  imports: [Skeleton],
  template: '<section class="panel" [attr.aria-busy]="loading() || null">@if (loading()) { <ds-skeleton class="panel-skeleton" [lines]="skeletonLines()" /> } @else { <ng-content /> }</section>',
  styleUrl: './panel.css',
})
export class Panel {
  /** Shows placeholder lines instead of the content while its data loads. */
  readonly loading = input(false);
  readonly skeletonLines = input(3);
}
