import { Component, computed, input } from '@angular/core';

export interface DecisionCounts { readonly approved: number; readonly changesRequested: number; readonly rejected: number; readonly pending: number }

@Component({
  selector: 'ds-decision-bar',
  standalone: true,
  template: `<span class="track" role="img" [class.track--loading]="loading()" [attr.aria-label]="loading() ? 'Loading decisions' : label()">
    @if (!loading()) { @for (part of parts(); track part.kind) { @if (part.count) { <span class="part" [attr.data-kind]="part.kind" [style.flex-grow]="part.count"></span> } } }
  </span>`,
  styleUrl: './decision-bar.css',
})
export class DecisionBar {
  readonly counts = input<DecisionCounts>({ approved: 0, changesRequested: 0, rejected: 0, pending: 0 });
  /** Shows an empty pulsing track while the counts load. */
  readonly loading = input(false);
  protected readonly parts = computed(() => {
    const counts = this.counts();
    return [{ kind: 'approved', count: counts.approved }, { kind: 'changes', count: counts.changesRequested }, { kind: 'rejected', count: counts.rejected }, { kind: 'pending', count: counts.pending }];
  });
  protected readonly label = computed(() => {
    const counts = this.counts();
    return `${counts.approved} approved, ${counts.changesRequested} changes requested, ${counts.rejected} rejected, ${counts.pending} pending`;
  });
}
