import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Dialog } from './dialog';

@Component({
  standalone: true,
  imports: [Dialog],
  template: `<ds-dialog title="What changed" [(open)]="open"><p dsDialogToolbar>Views</p><p>Body</p></ds-dialog>`,
})
class Host { readonly open = signal(false); }

describe('Dialog', () => {
  it('opens from its model, names itself by its title and closes from the close button', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const dialog = (fixture.nativeElement as HTMLElement).querySelector('dialog')!;
    expect(dialog.open).toBe(false);

    fixture.componentInstance.open.set(true);
    await fixture.whenStable();
    expect(dialog.hasAttribute('open')).toBe(true);
    expect(dialog.querySelector(`#${dialog.getAttribute('aria-labelledby')}`)?.textContent).toBe('What changed');
    expect(dialog.querySelector('.ds-dialog__toolbar')?.textContent).toBe('Views');
    expect(dialog.querySelector('.ds-dialog__body')?.textContent).toBe('Body');

    dialog.querySelector<HTMLButtonElement>('.ds-dialog__close')!.click();
    await fixture.whenStable();
    expect(fixture.componentInstance.open()).toBe(false);
    expect(dialog.hasAttribute('open')).toBe(false);
  });

  it('renders a narrow confirmation dialog when size is small', async () => {
    TestBed.overrideTemplate(Host, `<ds-dialog title="Remove?" size="small" [(open)]="open"><p>Body</p></ds-dialog>`);
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    expect((fixture.nativeElement as HTMLElement).querySelector('dialog')!.classList).toContain('ds-dialog--small');
  });
});
