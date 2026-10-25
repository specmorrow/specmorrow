import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { DsInput } from './text-field';

@Component({
  imports: [DsInput],
  standalone: true,
  template: `
    <label for="name">Name</label>
    <input id="name" dsInput placeholder="Your name" aria-invalid="true" [value]="name()" (input)="name.set($any($event.target).value)" />
    <label for="note">Note</label>
    <textarea id="note" dsInput rows="3" maxlength="20" disabled></textarea>
    <label for="scope">Scope</label>
    <select id="scope" dsInput><option value="a">A</option><option value="b">B</option></select>
    <input type="checkbox" />
  `,
})
class TextFieldHost {
  readonly name = signal('Ada');
}

describe('Text field directive', () => {
  it('styles input, textarea and select while keeping native attributes, labels and bindings', async () => {
    const fixture = TestBed.createComponent(TextFieldHost);
    await fixture.whenStable();
    const root = fixture.nativeElement as HTMLElement;
    const input = root.querySelector<HTMLInputElement>('#name')!;
    const textarea = root.querySelector<HTMLTextAreaElement>('#note')!;
    const select = root.querySelector<HTMLSelectElement>('#scope')!;

    for (const [field, label] of [[input, 'Name'], [textarea, 'Note'], [select, 'Scope']] as const) {
      expect(field.classList.contains('ds-input')).toBe(true);
      expect(field.labels?.[0]?.textContent).toBe(label);
    }
    expect(root.querySelector('input[type="checkbox"]')!.classList.contains('ds-input')).toBe(false);

    expect(input.placeholder).toBe('Your name');
    expect(input.getAttribute('aria-invalid')).toBe('true');
    expect(input.value).toBe('Ada');
    input.value = 'Grace';
    input.dispatchEvent(new Event('input'));
    expect(fixture.componentInstance.name()).toBe('Grace');

    expect(textarea.disabled).toBe(true);
    expect(textarea.rows).toBe(3);
    expect(textarea.maxLength).toBe(20);
    expect(select.options.length).toBe(2);
  });
});
