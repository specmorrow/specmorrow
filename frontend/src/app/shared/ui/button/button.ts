import { Directive, input } from '@angular/core';

@Directive({
  selector: 'button[dsButton]',
  standalone: true,
  host: {
    type: 'button',
    class: 'ds-button',
    '[class.ds-button--primary]': 'variant() === "primary"',
    '[class.ds-button--secondary]': 'variant() === "secondary"',
    '[class.ds-button--danger]': 'variant() === "danger"',
    '[class.ds-button--sm]': 'size() === "sm"',
    '[class.ds-button--md]': 'size() === "md"',
  },
})
export class DsButton {
  readonly variant = input<'primary' | 'secondary' | 'danger'>('primary');
  readonly size = input<'sm' | 'md'>('md');
}
