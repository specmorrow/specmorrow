import { Component, ElementRef, effect, input, model, viewChild } from '@angular/core';

/** A modal on the native dialog element: it traps focus, closes on Escape and returns focus to the opener. */
@Component({
  selector: 'ds-dialog',
  standalone: true,
  template: `
    <!-- eslint-disable-next-line @angular-eslint/template/click-events-have-key-events, @angular-eslint/template/interactive-supports-focus -- backdrop click; Escape closes the native dialog -->
    <dialog #dialog [class.ds-dialog--small]="size() === 'small'" [attr.aria-labelledby]="titleId" (close)="open.set(false)" (click)="backdrop($event)">
      <header class="ds-dialog__head">
        <h2 [id]="titleId">{{ title() }}</h2>
        <button type="button" class="ds-dialog__close" aria-label="Close" (click)="open.set(false)">×</button>
      </header>
      <div class="ds-dialog__toolbar"><ng-content select="[dsDialogToolbar]" /></div>
      <div class="ds-dialog__body"><ng-content /></div>
    </dialog>`,
  styleUrl: './dialog.css',
})
export class Dialog {
  private static next = 0;
  readonly title = input.required<string>();
  readonly open = model(false);
  /** `small` fits a short confirmation; the default fits comparisons and forms. */
  readonly size = input<'large' | 'small'>('large');
  protected readonly titleId = `ds-dialog-${Dialog.next++}`;
  private readonly dialog = viewChild.required<ElementRef<HTMLDialogElement>>('dialog');

  constructor() {
    effect(() => {
      const dialog = this.dialog().nativeElement;
      // jsdom has no showModal; the open attribute keeps the content testable.
      if (this.open() && !dialog.open) {
        if (dialog.showModal) dialog.showModal(); else dialog.setAttribute('open', '');
      } else if (!this.open() && dialog.open) {
        if (dialog.close) dialog.close(); else dialog.removeAttribute('open');
      }
    });
  }

  // A click on the dialog element itself, not its content, is a click on the backdrop.
  protected backdrop(event: MouseEvent): void {
    if (event.target === this.dialog().nativeElement) this.open.set(false);
  }
}
