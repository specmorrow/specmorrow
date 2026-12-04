import { Component, signal } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { TextDiff, type TextDiffView } from './text-diff';

@Component({
  standalone: true,
  imports: [TextDiff],
  template: `<ng-template #upper let-text>{{ text.toUpperCase() }}</ng-template>
    <ds-text-diff beforeLabel="Old" afterLabel="New" quoteSource [view]="view()" [hideUnchanged]="hide()" [textTemplate]="upper" [render]="render"
      before="Same line.\nOld line." after="Same line.\nNew line.\nAdded line." />`,
})
class Host {
  readonly view = signal<TextDiffView>('split');
  readonly hide = signal(false);
  readonly render = (markdown: string) => `<p>${markdown}</p>`;
}

describe('TextDiff', () => {
  const setup = async () => { const fixture = TestBed.createComponent(Host); await fixture.whenStable(); return { fixture, el: fixture.nativeElement as HTMLElement }; };

  it('pairs changed lines side by side, renders the new side through the template and can hide unchanged rows', async () => {
    const { fixture, el } = await setup();
    expect([...el.querySelectorAll('.split-head span')].map(item => item.textContent)).toEqual(['', 'Old', 'New']);
    expect([...el.querySelectorAll('.split-row .removed')].map(item => item.textContent)).toEqual(['Old line.']);
    expect([...el.querySelectorAll('.split-row .added')].map(item => item.textContent)).toEqual(['NEW LINE.', 'ADDED LINE.']);
    expect(el.querySelector('.split-row .added')!.hasAttribute('data-quote-source')).toBe(true);
    fixture.componentInstance.hide.set(true); await fixture.whenStable();
    expect(el.querySelectorAll('.split-row')).toHaveLength(2);
  });

  it('lists unified lines with their sign and keeps removed text plain', async () => {
    const { fixture, el } = await setup();
    fixture.componentInstance.view.set('unified'); await fixture.whenStable();
    expect([...el.querySelectorAll('.unified-diff > div')].map(item => item.textContent)).toEqual([' SAME LINE.', '+NEW LINE.', '+ADDED LINE.', '−Old line.']);
    expect(el.querySelector('.unified-diff .removed')!.hasAttribute('data-quote-source')).toBe(false);
  });

  it('renders runs inline with the removed text before the added', async () => {
    const { fixture, el } = await setup();
    fixture.componentInstance.view.set('rendered'); await fixture.whenStable();
    expect([...el.querySelectorAll('.rendered-diff > div')].map(item => [item.getAttribute('data-kind'), item.innerHTML])).toEqual([
      ['same', '<p>Same line.</p>'], ['removed', '<p>Old line.</p>'], ['added', '<p>New line.\nAdded line.</p>'],
    ]);
  });

  it('renders inline Markdown on both sides when given an inline renderer', async () => {
    @Component({ standalone: true, imports: [TextDiff], template: `<ds-text-diff [inline]="bold" before="Old **rule**." after="New **rule**." />` })
    class InlineHost { readonly bold = (text: string) => text.replace(/\*\*([^*]+)\*\*/g, '<strong>$1</strong>'); }
    const fixture = TestBed.createComponent(InlineHost); await fixture.whenStable();
    const el = fixture.nativeElement as HTMLElement;
    expect([...el.querySelectorAll('.split-row strong')].map(item => item.textContent)).toEqual(['rule', 'rule']);
    expect(el.textContent).not.toContain('**');
  });
});
