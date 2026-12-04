import { Component, input } from '@angular/core';

@Component({
  selector: 'ds-alert',
  standalone: true,
  template: '<div class="ds-alert__message"><ng-content /></div><ng-content select="[dsAlertAction]" />',
  styleUrl: './alert.css',
  host: {
    // Danger interrupts assistive technology; warning and success are announced politely.
    '[attr.role]': 'tone() === "danger" ? "alert" : "status"',
    '[class.ds-alert--warning]': 'tone() === "warning"',
    '[class.ds-alert--success]': 'tone() === "success"',
  },
})
export class Alert {
  readonly tone = input<'danger' | 'warning' | 'success'>('danger');
}
