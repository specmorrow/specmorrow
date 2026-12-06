import { signal } from '@angular/core';
import { ComponentFixture, TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { ChangeRequestThreadDto } from '@core/api/generated';
import { ChangeRequestThread } from './change-request-thread';
import { MentionDirectory } from './mention-directory';

const ada = { subject: 'ada', displayName: 'Ada Lovelace' };
const thread = (overrides: Partial<ChangeRequestThreadDto> = {}): ChangeRequestThreadDto => ({
  ref: 't1', number: 'CR-0042', kind: 'CHANGE_REQUEST', path: 'changes/demo/specs/p/spec.md', requirement: 'Profile', contentVersion: 1, status: 'OPEN', outdated: false,
  requestedBy: ada, requestedAt: new Date('2026-10-18T09:00:00Z'), messages: [{ kind: 'REQUEST', body: 'Be specific', author: ada, createdAt: new Date('2026-10-18T09:00:00Z') }], ...overrides,
});

describe('change request thread: number and proposals', () => {
  let fixture: ComponentFixture<ChangeRequestThread>;
  let writeText: ReturnType<typeof vi.fn>;
  const text = () => (fixture.nativeElement as HTMLElement).textContent ?? '';
  const button = (label: string) => [...fixture.nativeElement.querySelectorAll('button')].find((candidate: HTMLButtonElement) => candidate.textContent?.trim() === label) as HTMLButtonElement | undefined;
  const show = (dto: ChangeRequestThreadDto, canDiscuss = true) => {
    fixture.componentRef.setInput('thread', dto); fixture.componentRef.setInput('canDiscuss', canDiscuss); fixture.detectChanges();
  };

  beforeEach(() => {
    writeText = vi.fn().mockResolvedValue(undefined);
    Object.defineProperty(navigator, 'clipboard', { value: { writeText }, configurable: true });
    TestBed.configureTestingModule({ imports: [ChangeRequestThread], providers: [{ provide: MentionDirectory, useValue: { projectRef: signal('p'), search: vi.fn() } }] });
    fixture = TestBed.createComponent(ChangeRequestThread);
  });

  it('SP-C-0019 Copy the number: the number is on the clipboard and the member is told', async () => {
    show(thread());
    expect(text()).toContain('CR-0042');
    button('Copy')!.click(); await fixture.whenStable(); fixture.detectChanges();
    expect(writeText).toHaveBeenCalledWith('CR-0042');
    expect(fixture.nativeElement.querySelector('[role="status"]').textContent).toContain('Copied CR-0042');
  });

  it('SP-C-0019 Copy fails: the member is told to copy it by hand', async () => {
    writeText.mockRejectedValue(new Error('denied'));
    show(thread());
    button('Copy')!.click(); await fixture.whenStable(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('[role="status"]').textContent).toContain('Could not copy');
  });

  it('SP-C-0019 A discussion shows no number', () => {
    show(thread({ kind: 'DISCUSSION', number: undefined }));
    expect(button('Copy')).toBeUndefined();
  });

  it('SP-C-0020 The command names the change request: the dialog shows it with a copy action and a sentence for clients without prompts', async () => {
    show(thread());
    button('Turn into a change proposal')!.click(); fixture.detectChanges();
    expect(text()).toContain('/mcp__specmorrow__propose-change CR-0042');
    expect(text()).toContain('Ask your assistant to use the Specmorrow propose-change prompt for CR-0042.');
    button('Copy command')!.click(); await fixture.whenStable();
    expect(writeText).toHaveBeenCalledWith('/mcp__specmorrow__propose-change CR-0042');
  });

  it('SP-C-0020 Not offered on a closed thread or a discussion', () => {
    show(thread({ status: 'ADDRESSED' })); expect(button('Turn into a change proposal')).toBeUndefined();
    show(thread({ status: 'RESOLVED' })); expect(button('Turn into a change proposal')).toBeUndefined();
    show(thread({ kind: 'DISCUSSION', number: undefined })); expect(button('Turn into a change proposal')).toBeUndefined();
  });

  it('SP-C-0020 Not offered to someone who cannot write in the project', () => {
    show(thread(), false);
    expect(button('Turn into a change proposal')).toBeUndefined();
  });

  it('SP-C-0021 A proposal appears on the thread: pull requests are listed oldest first and none is shown for none', () => {
    show(thread({ proposals: [12, 15] }));
    expect(text()).toContain('Proposed in pull request #12, #15');
    show(thread({ proposals: [] }));
    expect(text()).not.toContain('Proposed in pull request');
  });
});
