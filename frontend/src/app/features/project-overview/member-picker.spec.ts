import { Component, signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { MentionRecipientDto } from '@core/api/generated';
import { MemberPicker } from './member-picker';
import { MentionDirectory } from './mention-directory';

@Component({ standalone: true, imports: [MemberPicker], template: `<app-member-picker [(person)]="person" />` })
class Host { readonly person = signal<MentionRecipientDto | null>(null); }

const grace = { subject: 's-grace', username: 'grace', displayName: 'Grace Hopper' };

describe('SP-C-0017 requester picker', () => {
  let fixture: ComponentFixture<Host>;
  let search: ReturnType<typeof vi.fn>;
  const box = () => fixture.nativeElement.querySelector('input') as HTMLInputElement;
  const options = () => [...fixture.nativeElement.querySelectorAll('[role="option"]')] as HTMLElement[];
  const press = (key: string) => { box().dispatchEvent(new KeyboardEvent('keydown', { key, cancelable: true })); fixture.detectChanges(); };

  beforeEach(() => {
    search = vi.fn().mockResolvedValue({ hasMore: false, recipients: [{ subject: 's-greg', username: 'greg', displayName: 'Greg' }, grace] });
    TestBed.configureTestingModule({ imports: [Host], providers: [{ provide: MentionDirectory, useValue: { projectRef: signal('project-a'), search } }] });
    fixture = TestBed.createComponent(Host); fixture.detectChanges();
  });

  it('Choose a requester in the workspace: keyboard choice sets the person, clearing returns to the signed-in member', async () => {
    expect(box().placeholder).toContain('You');
    box().value = '@gr'; box().dispatchEvent(new Event('input')); await fixture.whenStable(); fixture.detectChanges();
    expect(search).toHaveBeenCalledWith('gr'); expect(box().getAttribute('aria-expanded')).toBe('true');
    press('ArrowDown'); press('Enter');
    expect(fixture.componentInstance.person()).toEqual(grace);
    expect(fixture.nativeElement.textContent).toContain('Grace Hopper');
    (fixture.nativeElement.querySelector('[aria-label^="Remove Grace Hopper"]') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(fixture.componentInstance.person()).toBeNull(); expect(box()).not.toBeNull();
  });

  it('Lookup fails or is superseded: obsolete answers are ignored and failures offer Retry', async () => {
    let finish!: (value: unknown) => void;
    search.mockReturnValueOnce(new Promise(resolve => { finish = resolve; })).mockRejectedValueOnce(new Error('down'));
    box().value = 'g'; box().dispatchEvent(new Event('input'));
    box().value = 'gr'; box().dispatchEvent(new Event('input')); await fixture.whenStable(); fixture.detectChanges();
    finish({ hasMore: false, recipients: [grace] }); await fixture.whenStable(); fixture.detectChanges();
    expect(options()).toHaveLength(0); expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('Retry');
  });
});
