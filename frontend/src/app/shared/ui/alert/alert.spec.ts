import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Alert } from './alert';

@Component({
  standalone: true,
  imports: [Alert],
  template: `<ds-alert>Projects could not be loaded.<button dsAlertAction (click)="retries.set(retries() + 1)">Retry</button></ds-alert><ds-alert tone="warning">No baseline yet.</ds-alert>`,
})
class Host { readonly retries = signal(0); }

describe('Alert', () => {
  it('announces danger as an alert, warning as a status, and runs the projected action', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const [danger, warning] = [...(fixture.nativeElement as HTMLElement).querySelectorAll('ds-alert')];

    expect(danger.getAttribute('role')).toBe('alert');
    expect(danger.className).toBe('');
    expect(danger.querySelector('.ds-alert__message')?.textContent).toBe('Projects could not be loaded.');
    expect(warning.getAttribute('role')).toBe('status');
    expect(warning.className).toBe('ds-alert--warning');

    const retry = danger.querySelector<HTMLButtonElement>(':scope > button[dsAlertAction]')!;
    retry.click();
    expect(fixture.componentInstance.retries()).toBe(1);
  });
});
