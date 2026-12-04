import { Component, input } from '@angular/core';

@Component({
  selector: 'ds-badge',
  standalone: true,
  template: '<ng-content />',
  styleUrl: './badge.css',
  host: {
    '[class.ds-badge--added]': 'variant() === "added"',
    '[class.ds-badge--modified]': 'variant() === "modified"',
    '[class.ds-badge--removed]': 'variant() === "removed"',
    '[class.ds-badge--count]': 'variant() === "count"',
  },
})
export class Badge {
  readonly variant = input<'neutral' | 'added' | 'modified' | 'removed' | 'count'>('neutral');
}
