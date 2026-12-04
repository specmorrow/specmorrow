import { Component, input } from '@angular/core';

@Component({
  selector: 'ds-check-mark',
  standalone: true,
  template: '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="m4.5 12.5 5 5L19.5 6" /></svg>',
  styleUrl: './check-mark.css',
  host: {
    '[class.ds-check-mark--sm]': 'size() === "sm"',
  },
})
export class CheckMark {
  readonly size = input<'sm' | 'md'>('md');
}
