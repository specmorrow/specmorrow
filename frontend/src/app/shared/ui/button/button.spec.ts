import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { DsButton } from './button';

@Component({
  imports: [DsButton],
  standalone: true,
  template: `
    <button dsButton>Primary</button>
    <button dsButton variant="secondary" size="sm" aria-label="Secondary action">Secondary</button>
    <button dsButton variant="danger" disabled (click)="activate()">Danger</button>
    <button dsButton type="submit">Submit</button>
  `,
})
class ButtonHost {
  activations = 0;

  activate(): void {
    this.activations += 1;
  }
}

describe('Button directive', () => {
  it('applies variants and sizes while preserving native button attributes', async () => {
    const fixture = TestBed.createComponent(ButtonHost);
    await fixture.whenStable();
    const [primary, secondary, danger, submit] = fixture.nativeElement.querySelectorAll('button') as NodeListOf<HTMLButtonElement>;

    expect(primary.classList.contains('ds-button--primary')).toBe(true);
    expect(primary.classList.contains('ds-button--md')).toBe(true);
    expect(primary.type).toBe('button');
    expect(secondary.classList.contains('ds-button--secondary')).toBe(true);
    expect(secondary.classList.contains('ds-button--sm')).toBe(true);
    expect(secondary.getAttribute('aria-label')).toBe('Secondary action');
    expect(danger.classList.contains('ds-button--danger')).toBe(true);
    danger.click();
    expect(fixture.componentInstance.activations).toBe(0);
    expect(submit.type).toBe('submit');
  });
});
