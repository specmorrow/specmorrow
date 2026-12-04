import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { MentionRecipientCollectionDto } from '@core/api/generated';
import { MentionDirectory } from './mention-directory';
import { MentionField } from './mention-field';
import type { DraftMention } from './mention-text';

@Component({
  standalone: true,
  imports: [MentionField],
  template: `<app-mention-field [(value)]="value" [(mentions)]="mentions" />`,
})
class Host {
  readonly value = signal('');
  readonly mentions = signal<DraftMention[]>([]);
}

const people: MentionRecipientCollectionDto = { hasMore: false, recipients: [
  { subject: 's-ada', username: 'ada', displayName: 'Ada Lovelace' }, { subject: 's-adam', username: 'adam', displayName: 'Adam Smith' }] };

describe('SP-C-0015 mention field', () => {
  let fixture: ComponentFixture<Host>;
  let search: ReturnType<typeof vi.fn>;
  const area = () => fixture.nativeElement.querySelector('textarea') as HTMLTextAreaElement;
  const options = () => [...fixture.nativeElement.querySelectorAll('[role="option"]')] as HTMLElement[];
  /** Option text without the decorative avatar's initials. */
  const optionText = (item: HTMLElement) => [...item.childNodes].filter(node => node.nodeName !== 'DS-AVATARS').map(node => node.textContent).join('').replace(/\s+/g, ' ').trim();
  const type = async (text: string) => {
    area().value = text; area().setSelectionRange(text.length, text.length); area().dispatchEvent(new Event('input'));
    await fixture.whenStable(); fixture.detectChanges();
  };
  const press = (key: string) => { area().dispatchEvent(new KeyboardEvent('keydown', { key, cancelable: true })); fixture.detectChanges(); };

  beforeEach(() => {
    search = vi.fn().mockResolvedValue(people);
    const directory = { projectRef: signal('project-a'), search } as unknown as MentionDirectory;
    TestBed.configureTestingModule({ imports: [Host], providers: [{ provide: MentionDirectory, useValue: directory }] });
    fixture = TestBed.createComponent(Host); fixture.detectChanges();
  });

  it('Choose a person by keyboard: arrows move, Enter inserts @username at the caret and keeps the reference', async () => {
    await type('Hi @ad');
    expect(search).toHaveBeenCalledWith('ad');
    expect(area().getAttribute('aria-expanded')).toBe('true'); expect(area().getAttribute('aria-describedby')).toBeTruthy();
    expect(fixture.nativeElement.textContent).toContain('My reviews');
    expect(options().map(optionText)).toEqual(['@ada Ada Lovelace', '@adam Adam Smith']);
    expect(options()[0].querySelector('ds-avatars')?.getAttribute('aria-hidden')).toBe('true');
    press('ArrowDown'); expect(options()[1].getAttribute('aria-selected')).toBe('true');
    press('ArrowUp'); press('Enter');
    expect(fixture.componentInstance.value()).toBe('Hi @ada ');
    expect(fixture.componentInstance.mentions()).toEqual([{ subject: 's-ada', username: 'ada', start: 3, end: 7 }]);
    expect(options()).toHaveLength(0);
  });

  it('Edit a selected mention: changing its text removes the reference', async () => {
    await type('Hi @ad'); press('Enter');
    await type('Hi @adx ');
    expect(fixture.componentInstance.mentions()).toEqual([]);
  });

  it('Suggestion lookup fails or is superseded: obsolete answers are ignored and failures offer Retry', async () => {
    let finish!: (value: MentionRecipientCollectionDto) => void;
    search.mockReturnValueOnce(new Promise(resolve => { finish = resolve; })).mockResolvedValueOnce({ hasMore: false, recipients: [people.recipients[1]] });
    await type('Hi @a'); await type('Hi @adam');
    finish(people); await fixture.whenStable(); fixture.detectChanges();
    expect(options().map(optionText)).toEqual(['@adam Adam Smith']);
    search.mockRejectedValueOnce(new Error('down')).mockResolvedValueOnce(people);
    await type('Hi @ada');
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('Retry');
    (fixture.nativeElement.querySelector('.mention-retry') as HTMLButtonElement).click(); await fixture.whenStable(); fixture.detectChanges();
    expect(options()).toHaveLength(2);
    press('Escape'); expect(options()).toHaveLength(0);
    expect(fixture.componentInstance.value()).toBe('Hi @ada');
  });
});
