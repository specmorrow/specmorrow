import { Component, effect, inject, input } from '@angular/core';
import { LoadingStatus } from './loading-status';

/** Marks a loading region: while rendered, its label shows in the shared spinner popup. The hidden copy keeps the text in the page without a second announcement. */
@Component({
  selector: 'ds-loading',
  standalone: true,
  template: '{{ label() }}',
  host: { hidden: '' },
})
export class Loading {
  readonly label = input.required<string>();

  constructor() {
    const status = inject(LoadingStatus);
    effect(onCleanup => onCleanup(status.start(this.label())));
  }
}
