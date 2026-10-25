import { Component, input, model } from '@angular/core';
import { Icon, type IconName } from '../icon/icon';

export interface SegmentedOption<T> {
  readonly value: T;
  readonly label: string;
  /** With an icon the segment shows icon and count; the label becomes its accessible name and tooltip. */
  readonly icon?: IconName;
  readonly count?: number;
}

@Component({
  selector: 'ds-segmented',
  standalone: true,
  imports: [Icon],
  template: `@for (option of options(); track option.value) {<button type="button" [attr.aria-pressed]="option.value === value()" [attr.aria-label]="option.icon ? option.label + ', ' + option.count : null" [attr.title]="option.icon ? option.label + ' · ' + option.count : null" (click)="value.set(option.value)">@if (option.icon) {<ds-icon [name]="option.icon" /><span aria-hidden="true">{{ option.count }}</span>} @else {{{ option.label }}}</button>}`,
  styleUrl: './segmented-control.css',
  host: {
    role: 'group',
    '[attr.aria-label]': 'label()',
  },
})
export class SegmentedControl<T> {
  readonly options = input.required<readonly SegmentedOption<T>[]>();
  readonly value = model.required<T>();
  readonly label = input.required<string>();
}
