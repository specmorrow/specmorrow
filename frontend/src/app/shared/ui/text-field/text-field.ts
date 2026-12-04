import { Directive } from '@angular/core';

@Directive({
  selector: 'input[dsInput], textarea[dsInput], select[dsInput]',
  standalone: true,
  host: { class: 'ds-input' },
})
export class DsInput {}
