import { Component, computed, input } from '@angular/core';

const LINE_WIDTHS = ['100%', '88%', '94%', '72%'];

@Component({
  selector: 'ds-skeleton',
  standalone: true,
  template: '@for (width of widths(); track $index) { <span class="bar" [style.width]="width"></span> }',
  styleUrl: './skeleton.css',
  host: { 'aria-hidden': 'true' },
})
export class Skeleton {
  readonly lines = input(3);
  /** Width of every line, such as `4ch`; varied widths read as text when omitted. */
  readonly width = input<string | null>(null);
  protected readonly widths = computed(() => Array.from({ length: this.lines() }, (_, index) =>
    this.width() ?? (index === this.lines() - 1 && index > 0 ? '60%' : LINE_WIDTHS[index % LINE_WIDTHS.length])));
}
