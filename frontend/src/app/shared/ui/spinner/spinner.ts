import { Component, computed, inject } from '@angular/core';
import { LoadingStatus } from './loading-status';

@Component({
  selector: 'ds-spinner',
  standalone: true,
  // The live region stays in the DOM so assistive technology announces each new label.
  template: `@if (label(); as label) { <span class="ds-spinner"><span class="ds-spinner__ring" aria-hidden="true"></span><span>{{ label }}</span></span> }`,
  styleUrl: './spinner.css',
  host: { role: 'status' },
})
export class Spinner {
  private readonly labels = inject(LoadingStatus).labels;
  protected readonly label = computed(() => {
    const [first, ...rest] = this.labels();
    return first === undefined ? '' : rest.length ? `${first} (+${rest.length} more)` : first;
  });
}
