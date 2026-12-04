import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { ChangeRequestThreadDto, ChangeReviewSummaryDto, OpenSpecSnapshotFileDto } from '@core/api/generated';
import { ChangeComparison } from './change-comparison';

const file = (path: string, content: string): OpenSpecSnapshotFileDto => ({ path, content, archived: false, contentHash: path });
const baseline = [file('specs/account/spec.md', [
  '# Account', '', '## Requirements', '',
  '### Requirement: Profile', 'Users SHALL see a profile.', '', '#### Scenario: Read', '- **WHEN** opened', '- **THEN** it shows', '',
  '### Requirement: Same', 'Unchanged rule.', '', '#### Scenario: Keep', '- **THEN** kept', '',
  '### Requirement: Legacy', 'Old <b>rule</b>.', '', '#### Scenario: Old', '- **THEN** old', '',
].join('\n'))];
const delta = file('changes/new/specs/account/spec.md', [
  '## ADDED Requirements', '', '### Requirement: Export', 'Users SHALL export <script>alert(1)</script> [x](javascript:alert(1)).', '', '#### Scenario: Download', '- **THEN** saved', '',
  '## MODIFIED Requirements', '', '### Requirement: Profile', 'Users SHALL see and edit a profile.', '', '#### Scenario: Read', '- **WHEN** opened', '- **THEN** it shows', '',
  '### Requirement: Same', 'Unchanged rule.', '', '#### Scenario: Keep', '- **THEN** kept', '',
  '### Requirement: Ghost', 'Not in baseline.', '',
  '## REMOVED Requirements', '', '### Requirement: Legacy', '**Reason**: replaced', '',
].join('\n'));
const second = file('changes/new/specs/project/spec.md', '## ADDED Requirements\n\n### Requirement: Rename\nProjects SHALL be renamed.\n');
const proposal = file('changes/new/proposal.md', '## Why\n\nUsers need exports.\n\n## What Changes\n- stuff');
const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'NOT_STARTED', total: 1, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 1, capabilities: ['account'],
  requirements: [{ path: delta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'h', decision: 'PENDING' }] };

const ada = { subject: 'ada', displayName: 'Ada Lovelace' }, grace = { subject: 'grace', displayName: 'Grace Hopper' };
const thread = (overrides: Partial<ChangeRequestThreadDto> = {}): ChangeRequestThreadDto => ({
  ref: 't1', kind: 'CHANGE_REQUEST', path: delta.path, requirement: 'Profile', contentVersion: 1, status: 'OPEN', outdated: false, requestedBy: ada, requestedAt: new Date('2026-10-18T09:00:00Z'),
  messages: [{ kind: 'REQUEST', body: 'Needs an effective date', author: ada, createdAt: new Date('2026-10-18T09:00:00Z') }], ...overrides });

describe('ChangeComparison scenarios', () => {
  let fixture: ComponentFixture<ChangeComparison>;
  const el = () => fixture.nativeElement as HTMLElement;
  const text = () => el().textContent ?? '';
  const button = (label: string) => [...el().querySelectorAll('button')].find(item => item.textContent?.trim() === label || item.getAttribute('aria-label') === label) as HTMLButtonElement;
  const click = (label: string) => { const target = button(label); expect(target, label).toBeTruthy(); target.click(); fixture.detectChanges(); };
  const decide = (value: string) => { (el().querySelector(`.requirement-decision-form input[value="${value}"]`) as HTMLInputElement).click(); fixture.detectChanges(); };
  const select = (heading: string) => { const target = [...el().querySelectorAll('.comparison-requirements button')].find(item => item.textContent?.includes(heading)) as HTMLButtonElement; target.click(); fixture.detectChanges(); };

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [ChangeComparison] });
    fixture = TestBed.createComponent(ChangeComparison);
    for (const [name, value] of Object.entries({ name: 'new', files: [proposal, delta, second], baseline, selectedPath: delta.path, sourceCommitSha: 'commit-a', review, reviewsState: 'ready' })) fixture.componentRef.setInput(name, value);
    fixture.detectChanges();
  });
  afterEach(() => TestBed.resetTestingModule());

  it('renders scenario step labels as bold Markdown', () => {
    select('Export');
    const scenario = el().querySelector('.scenario-text')!;
    expect(scenario.querySelector('strong')?.textContent).toBe('THEN');
    expect(scenario.textContent).toContain('saved');
    expect(scenario.textContent).not.toContain('**');
  });

  it('Compare a modified requirement', () => {
    select('Profile');
    const removed = el().querySelector('.split-row .removed'), added = el().querySelector('.split-row .added');
    expect(removed?.textContent).toBe('Users SHALL see a profile.'); expect(added?.textContent).toBe('Users SHALL see and edit a profile.');
    expect(text()).toContain('1 removed · 1 added'); expect(text()).toContain('Before · current spec');
    expect(text()).toContain('+1Added requirements'); expect(text()).toContain('~3Modified requirements'); expect(text()).toContain('−1Removed requirements');
  });

  it('Compare an added requirement', () => {
    expect(el().querySelector('.comparison-requirements button.active')?.textContent).toContain('Export');
    expect(el().querySelectorAll('.split-row .removed')).toHaveLength(0); expect(el().querySelectorAll('.split-row .added')).toHaveLength(1);
    expect(el().querySelector('.scenario-grid')?.textContent).toContain('ADDED');
  });

  it('Compare a removed requirement', () => {
    select('Legacy');
    expect(text()).toContain('This requirement is removed by the proposal.');
    expect(el().querySelector('.split-row .removed')?.textContent).toBe('Old <b>rule</b>.'); expect(el().querySelectorAll('.split-row .added')).toHaveLength(0);
    expect(el().querySelector('.scenario-grid')?.textContent).toContain('REMOVED');
  });

  it('Switch comparison mode', () => {
    select('Profile'); click('Unified');
    expect(el().querySelector('.unified-diff .removed')?.textContent).toContain('Users SHALL see a profile.');
    click('Rendered');
    expect(el().querySelector('.rendered-diff [data-kind="removed"]')?.textContent).toContain('Users SHALL see a profile.');
    expect(el().querySelector('.rendered-diff [data-kind="added"]')?.textContent).toContain('Users SHALL see and edit a profile.');
    expect(el().querySelector('.comparison-requirements button.active')?.textContent).toContain('Profile');
  });

  it('Show unchanged lines', () => {
    select('Same'); expect(el().querySelectorAll('.split-row')).toHaveLength(0);
    const box = el().querySelector('input[type="checkbox"]') as HTMLInputElement; box.click(); fixture.detectChanges();
    expect(el().querySelector('.split-row')?.textContent).toContain('Unchanged rule.');
  });

  it('Modified requirement without content differences', () => {
    select('Same'); expect(text()).toContain('no content differences were detected');
  });

  it('Requirement missing from the baseline', () => {
    select('Ghost'); expect(text()).toContain('No matching baseline requirement was found');
    fixture.componentRef.setInput('baseline', []); select('Profile');
    expect(text()).toContain('No matching baseline requirement was found'); expect(el().querySelectorAll('.split-row .removed')).toHaveLength(0);
  });

  it('Navigate between changed specs', () => {
    const selected = vi.fn(); fixture.componentInstance.specSelected.subscribe(selected);
    expect(text()).toContain('Spec 1 of 2'); click('Next spec'); expect(selected).toHaveBeenCalledWith(second);
    fixture.componentRef.setInput('selectedPath', second.path); fixture.detectChanges();
    expect(text()).toContain('Spec 2 of 2'); expect(el().querySelector('.comparison-requirements button.active')?.textContent).toContain('Rename');
  });

  it('Colours the changed-spec decision badge by status', () => {
    fixture.componentRef.setInput('review', { ...review, requirements: review.requirements.map(item => ({ ...item, decision: 'APPROVED' })) }); fixture.detectChanges();
    expect(el().querySelector('.comparison-spec-bar ds-badge')?.classList).toContain('ds-badge--added');
  });

  it('Record a decision from the comparison', () => {
    const decision = vi.fn(); fixture.componentInstance.decision.subscribe(decision);
    select('Profile'); decide('APPROVED'); click('Record decision');
    expect(decision).toHaveBeenCalledWith({ requirement: review.requirements[0], decision: 'APPROVED' });
    fixture.componentRef.setInput('review', { ...review, requirements: [{ ...review.requirements[0], decision: 'APPROVED' }] }); fixture.detectChanges();
    expect(el().querySelector('.comparison-requirements button.active')?.textContent).toContain('Profile'); expect(el().querySelector('.change-decision-panel h2')?.textContent).toBe('Approved');
  });

  it('See who decided and the activity beside the comparison, and reject with a reason', () => {
    const decidedAt = new Date('2026-10-16T10:00:00Z');
    fixture.componentRef.setInput('review', { ...review, requirements: [{ ...review.requirements[0], decision: 'APPROVED', decidedBy: { subject: 's', displayName: 'Ada' }, decidedAt }] });
    fixture.componentRef.setInput('history', [{ path: delta.path, requirement: 'Profile', decision: 'APPROVED', decidedBy: { subject: 's', displayName: 'Ada' }, decidedAt, current: false }]);
    fixture.componentRef.setInput('historyState', 'ready');
    const decision = vi.fn(); fixture.componentInstance.decision.subscribe(decision);
    select('Profile');
    expect(el().querySelector('.decision-attribution')?.textContent).toContain('Approved by Ada');
    expect(el().querySelector('.requirement-activity li')?.textContent).toContain('Earlier content');
    decide('REJECTED'); expect(button('Record decision').disabled).toBe(true);
    const field = el().querySelector('.requirement-decision-form textarea') as HTMLTextAreaElement; field.value = 'Out of scope'; field.dispatchEvent(new Event('input')); fixture.detectChanges();
    click('Record decision');
    expect(decision).toHaveBeenCalledWith({ requirement: expect.objectContaining({ requirement: 'Profile' }), decision: 'REJECTED', reason: 'Out of scope' });
  });

  it('Inspect the raw file diff', () => {
    const raw = el().querySelector('details.raw-diff') as HTMLDetailsElement;
    expect(raw.open).toBe(false); expect(raw.textContent).toContain('Context only'); expect(raw.querySelector('summary')?.textContent).toMatch(/\d+ added · \d+ removed/);
  });

  it('Compared content contains HTML', () => {
    for (const mode of ['Side by side', 'Unified', 'Rendered']) {
      click(mode);
      expect(el().querySelector('script')).toBeNull(); expect(el().querySelector('a[href^="javascript"]')).toBeNull();
    }
    select('Legacy'); expect(el().querySelector('.rendered-diff b')).toBeNull();
  });

  it('shows the proposal reason without listing proposal, design, or tasks files', () => {
    expect(el().querySelector('.comparison-why')?.textContent).toContain('Users need exports.');
    expect([...el().querySelectorAll('.comparison-tabs button')].map(item => item.textContent?.trim())).toEqual(['account', 'project']);
  });

  describe('archived change', () => {
    const earlier = [file('changes/archive/2026-10-02-edit/specs/account/spec.md', '## RENAMED Requirements\n- FROM: `### Requirement: Old profile`\n- TO: `### Requirement: Profile`\n'),
      file('changes/archive/2026-10-01-start/specs/account/spec.md', '## ADDED Requirements\n### Requirement: Old profile\nArchived first text.\n\n#### Scenario: Read\n- **THEN** first')];
    beforeEach(() => {
      fixture.componentRef.setInput('archived', true);
      fixture.componentRef.setInput('earlierArchives', [[earlier[0]], [earlier[1], file('changes/archive/2026-10-01-start/proposal.md', 'x')]]);
      fixture.componentRef.setInput('review', undefined); fixture.detectChanges();
    });

    it('Reconstruct a modified requirement from an earlier archive and follow a rename', () => {
      select('Profile');
      expect(el().querySelector('.split-row .removed')?.textContent).toBe('Archived first text.');
      expect(el().querySelector('.split-row .added')?.textContent).toBe('Users SHALL see and edit a profile.');
      expect(text()).toContain('Before · reconstructed from earlier archives'); expect(text()).toContain('Earlier archived changes');
    });

    it('Prior text is not available: the requirement predates the archived changes', () => {
      select('Legacy'); expect(text()).toContain('This requirement existed before the first archived change in this snapshot');
      expect(el().querySelectorAll('.split-row .removed')).toHaveLength(0); expect(text()).toContain('Scenario changes cannot be determined');
    });

    it('Same-day order proven by content: a same-day ADDED precedes this change and supplies the before text', () => {
      fixture.componentRef.setInput('sameDayArchives', [[file('changes/archive/2026-10-03-other/specs/account/spec.md', '## ADDED Requirements\n### Requirement: Legacy\nSame-day text.')]]);
      fixture.detectChanges(); select('Legacy');
      expect(el().querySelector('.split-row .removed')?.textContent).toBe('Same-day text.');
      expect(text()).not.toContain('Changed by another change archived on the same day');
    });

    it('Prior text is not available: same-day order not proven, so no before text is guessed', () => {
      fixture.componentRef.setInput('sameDayArchives', [
        [file('changes/archive/2026-10-03-a/specs/account/spec.md', '## MODIFIED Requirements\n### Requirement: Legacy\nFirst guess.')],
        [file('changes/archive/2026-10-03-b/specs/account/spec.md', '## MODIFIED Requirements\n### Requirement: Legacy\nSecond guess.')]]);
      fixture.detectChanges(); select('Legacy');
      expect(text()).toContain('Changed by another change archived on the same day');
      expect(text()).not.toContain('First guess.'); expect(text()).not.toContain('Second guess.');
      expect(el().querySelectorAll('.split-row .removed')).toHaveLength(0);
    });

    it('Use the baseline saved for the archived change (SP-RV-0006)', () => {
      fixture.componentRef.setInput('priorSpecs', [{ path: 'specs/account/spec.md', available: true, content: '### Requirement: Legacy\nSaved before text.' }]);
      fixture.detectChanges(); select('Legacy');
      expect(el().querySelector('.split-row .removed')?.textContent).toBe('Saved before text.');
      expect(text()).toContain('Before · baseline before this change'); expect(text()).toContain('Baseline before this change');
      expect(text()).not.toContain('This requirement existed before the first archived change');
    });

    it('Saved baseline does not contain the requirement', () => {
      fixture.componentRef.setInput('priorSpecs', [{ path: 'specs/account/spec.md', available: true, content: '### Requirement: Other\nOther text.' }]);
      fixture.detectChanges(); select('Legacy');
      expect(text()).toContain('This requirement was not in the baseline before this change.');
      expect(el().querySelectorAll('.split-row .removed')).toHaveLength(0);
    });

    it('An unavailable saved baseline falls back to reconstruction from earlier archives', () => {
      fixture.componentRef.setInput('priorSpecs', [{ path: 'specs/account/spec.md', available: false }]);
      fixture.detectChanges(); select('Profile');
      expect(el().querySelector('.split-row .removed')?.textContent).toBe('Archived first text.');
      expect(text()).toContain('Before · reconstructed from earlier archives');
    });

    it('Archived comparison is read only', () => {
      expect(text()).toContain('Archived change · read only'); expect(el().querySelector('.requirement-decision-form')).toBeNull(); expect(el().querySelector('details.raw-diff')).toBeNull();
    });
  });
  it('Discuss a change request', () => {
    const reply = vi.fn(); fixture.componentInstance.reply.subscribe(reply);
    fixture.componentRef.setInput('threads', [thread()]); fixture.componentRef.setInput('viewerSubject', 'grace'); fixture.detectChanges();
    select('Profile');
    expect(el().querySelector('.comparison-main app-change-request-thread')).toBeNull(); expect(el().querySelector('.comparison-main .split-diff')).toBeTruthy();
    const card = el().querySelector('.comparison-decision app-change-request-thread')!;
    expect(card.textContent).toContain('Ada Lovelace requested a change'); expect(card.textContent).toContain('Needs an effective date'); expect(card.textContent).toContain('Open');
    const box = card.querySelector('textarea') as HTMLTextAreaElement; box.value = 'Will add it'; box.dispatchEvent(new Event('input')); fixture.detectChanges();
    click('Reply');
    expect(reply).toHaveBeenCalledWith({ thread: thread(), body: 'Will add it', mentions: [] });
    fixture.componentRef.setInput('threads', [thread({ messages: [...thread().messages, { kind: 'REPLY', body: 'Will add it', author: grace, createdAt: new Date('2026-10-18T10:00:00Z') }] })]); fixture.detectChanges();
    expect(el().querySelector('.thread-messages')?.textContent).toContain('Will add it');
  });

  it('Request a change on selected text', () => {
    const decision = vi.fn(); fixture.componentInstance.decision.subscribe(decision);
    select('Profile'); decide('CHANGES_REQUESTED');
    const cell = el().querySelector('.split-row [data-quote-source].added')!;
    const proposed = document.createTreeWalker(cell, NodeFilter.SHOW_TEXT).nextNode()!;
    const range = document.createRange(); range.setStart(proposed, 6); range.setEnd(proposed, 26);
    window.getSelection()!.removeAllRanges(); window.getSelection()!.addRange(range);
    el().querySelector('.comparison-main')!.dispatchEvent(new MouseEvent('mouseup', { bubbles: true })); fixture.detectChanges();
    expect(el().querySelector('.requirement-decision-quote q')?.textContent).toBe('SHALL see and edit a');
    const [reason, suggestion] = [...el().querySelectorAll('.requirement-decision-form textarea')] as HTMLTextAreaElement[];
    reason.value = 'Too broad'; reason.dispatchEvent(new Event('input')); suggestion.value = 'SHALL see a profile'; suggestion.dispatchEvent(new Event('input')); fixture.detectChanges();
    click('Record decision');
    expect(decision).toHaveBeenCalledWith(expect.objectContaining({ decision: 'CHANGES_REQUESTED', reason: 'Too broad', quote: 'SHALL see and edit a', suggestion: 'SHALL see a profile' }));
    fixture.componentRef.setInput('threads', [thread({ quote: 'SHALL see and edit a', suggestion: 'SHALL see a profile' })]); fixture.detectChanges();
    expect(el().querySelector('.comparison-decision .thread-quote')?.textContent).toContain('SHALL see and edit a');
    expect(el().querySelector('.split-row .thread-quote-mark')?.textContent).toBe('SHALL see and edit a'); expect(el().querySelector('.split-row .thread-marker')?.textContent).toBe('1');
    expect(el().querySelector('.thread-suggestion .removed')?.textContent).toContain('SHALL see and edit a'); expect(el().querySelector('.thread-suggestion .added')?.textContent).toContain('SHALL see a profile');
  });

  it('Requester sees resolve actions', () => {
    fixture.componentRef.setInput('threads', [thread({ status: 'ADDRESSED' })]); fixture.componentRef.setInput('viewerSubject', 'ada'); fixture.detectChanges();
    select('Profile');
    const status = vi.fn(); fixture.componentInstance.threadStatus.subscribe(status);
    expect(button('Reopen')).toBeTruthy(); click('Resolve');
    expect(status).toHaveBeenCalledWith({ thread: thread({ status: 'ADDRESSED' }), status: 'RESOLVED' });
    fixture.componentRef.setInput('viewerSubject', 'grace'); fixture.detectChanges();
    expect(button('Resolve')).toBeUndefined(); expect(button('Reopen')).toBeUndefined(); expect(text()).toContain('Only Ada Lovelace can resolve this request');
  });

  it('Find requests waiting on me', () => {
    fixture.componentRef.setInput('threads', [thread({ status: 'ADDRESSED' }), thread({ ref: 't2', requirement: 'Same', requestedBy: grace })]); fixture.componentRef.setInput('viewerSubject', 'ada'); fixture.detectChanges();
    expect([...el().querySelectorAll('.comparison-requirements .thread-count')].map(item => item.getAttribute('aria-label'))).toEqual(['1 unresolved change requests', '1 unresolved change requests']);
    click('1 open'); click('All');
    expect(el().querySelector('.change-requests')?.getAttribute('role')).toBe('dialog');
    expect(el().querySelectorAll('.drawer-list li')).toHaveLength(2);
    (el().querySelector('.change-requests input[type="checkbox"]') as HTMLInputElement).click(); fixture.detectChanges();
    const rows = el().querySelectorAll('.drawer-list li');
    expect(rows).toHaveLength(1); expect(rows[0].textContent).toContain('Profile');
  });

  it('Jump to a thread', () => {
    const selected = vi.fn(); fixture.componentInstance.specSelected.subscribe(selected);
    fixture.componentRef.setInput('threads', [thread({ path: second.path, requirement: 'Rename' })]); fixture.detectChanges();
    click('1 open'); (el().querySelector('.drawer-list .thread-link') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(selected).toHaveBeenCalledWith(second);
    fixture.componentRef.setInput('selectedPath', second.path); fixture.detectChanges();
    expect(el().querySelector('.comparison-requirements button.active')?.textContent).toContain('Rename');
    expect(el().querySelector('.comparison-decision article.thread')).toBeTruthy(); expect(el().querySelector('.change-requests')).toBeNull();
  });
  it('Marker opens its thread', () => {
    fixture.componentRef.setInput('threads', [thread({ quote: 'SHALL see' }), thread({ ref: 't2', quote: 'a profile', messages: [{ kind: 'REQUEST', body: 'Second point', author: grace, createdAt: new Date('2026-10-18T09:30:00Z') }] })]); fixture.detectChanges();
    select('Profile');
    expect(el().querySelectorAll('.comparison-decision article.thread')).toHaveLength(1); expect(el().querySelector('.comparison-decision article.thread')?.textContent).toContain('Needs an effective date');
    click('Change request 2');
    const expanded = el().querySelectorAll('.comparison-decision article.thread');
    expect(expanded).toHaveLength(1); expect(expanded[0].textContent).toContain('Second point'); expect(el().querySelectorAll('.comparison-decision .thread-row')).toHaveLength(1);
  });

  it('Re-review after a new revision', () => {
    fixture.componentRef.setInput('threads', [thread({ outdated: true, requestedText: '### Requirement: Profile\nUsers SHALL see a profile.' })]); fixture.detectChanges();
    select('Profile'); click('Since request');
    const lines = [...el().querySelectorAll('[aria-label="Changes since the request"] > div')];
    expect(lines.find(line => line.classList.contains('removed'))?.textContent).toContain('Users SHALL see a profile.');
    expect(lines.find(line => line.classList.contains('added'))?.textContent).toContain('Users SHALL see and edit a profile.');
    fixture.componentRef.setInput('threads', [thread()]); fixture.detectChanges();
    expect(button('Since request')).toBeUndefined(); expect(el().querySelector('.split-diff')).toBeTruthy();
  });
  describe('activity timeline (SP-RV-0009)', () => {
    const at = new Date('2026-10-18T09:00:00Z');
    const requested = { path: delta.path, requirement: 'Profile', decision: 'CHANGES_REQUESTED' as const, reason: 'Needs an effective date', decidedBy: ada, decidedAt: at, current: true };
    const lines = () => [...el().querySelectorAll('.requirement-activity li')] as HTMLElement[];
    const openDecisionTab = () => { (el().querySelector('#tab-decision') as HTMLButtonElement).click(); fixture.detectChanges(); };

    it('Change request links to its thread', () => {
      fixture.componentRef.setInput('history', [requested]); fixture.componentRef.setInput('historyState', 'ready');
      fixture.componentRef.setInput('threads', [thread(), thread({ ref: 't2', requestedAt: new Date('2026-10-18T08:00:00Z'), messages: [{ kind: 'REQUEST', body: 'Other point', author: ada, createdAt: new Date('2026-10-18T08:00:00Z') }] })]); fixture.detectChanges();
      select('Profile'); (el().querySelector('.comparison-decision .thread-row') as HTMLButtonElement).click(); fixture.detectChanges(); openDecisionTab();
      expect(lines()[0].textContent).toContain('Changes requested by Ada Lovelace'); expect(lines()[0].textContent).not.toContain('Reason:');
      click('Thread 1');
      expect(el().querySelector('.comparison-decision article.thread')?.textContent).not.toContain('Other point');
      expect(el().querySelector('#tab-discussion')?.getAttribute('aria-selected')).toBe('true');
      expect(el().querySelector('.comparison-decision article.thread')?.textContent).toContain('Needs an effective date');
    });

    it('Thread events in the activity', () => {
      fixture.componentRef.setInput('history', [requested]); fixture.componentRef.setInput('historyState', 'ready');
      fixture.componentRef.setInput('threads', [thread({ status: 'ADDRESSED', messages: [...thread().messages,
        { kind: 'REPLY', body: 'Secret reply text', author: grace, createdAt: new Date('2026-10-18T10:00:00Z') },
        { kind: 'STATUS', status: 'ADDRESSED', author: grace, createdAt: new Date('2026-10-18T11:00:00Z') }] })]); fixture.detectChanges();
      select('Profile'); openDecisionTab();
      expect(el().querySelector('.requirement-activity header span')?.textContent).toBe('3');
      expect(lines().map(line => line.querySelector('strong')?.textContent?.trim())).toEqual(['Grace Hopper marked addressed · thread 1', 'Grace Hopper replied · thread 1', 'Changes requested by Ada Lovelace']);
      expect(el().querySelector('.requirement-activity')?.textContent).not.toContain('Secret reply text');
    });

    it('A rejection keeps its reason on one expandable line', () => {
      fixture.componentRef.setInput('history', [{ ...requested, decision: 'REJECTED', reason: 'Out of scope', previousDecision: 'APPROVED' }]); fixture.componentRef.setInput('historyState', 'ready'); fixture.detectChanges();
      select('Profile');
      const reason = el().querySelector('.requirement-activity details.history-reason') as HTMLDetailsElement;
      expect(reason.querySelector('summary')?.textContent).toBe('Reason: Out of scope'); expect(lines()[0].textContent).toContain('was Approved');
    });
  });

  it('Request a change on a scenario', () => {
    const decision = vi.fn(); fixture.componentInstance.decision.subscribe(decision);
    fixture.componentRef.setInput('review', { ...review, requirements: [...review.requirements, { path: delta.path, requirement: 'Export', contentHash: 'e', decision: 'PENDING' }] }); fixture.detectChanges();
    select('Export'); click('Request change on scenario Download');
    expect(el().querySelector('#tab-decision')?.getAttribute('aria-selected')).toBe('true');
    expect(el().querySelector('.requirement-decision-quote q')?.textContent).toBe('Scenario: Download');
    expect((el().querySelector('.requirement-decision-form input[value="CHANGES_REQUESTED"]') as HTMLInputElement).checked).toBe(true);
    const reason = el().querySelector('.requirement-decision-form textarea') as HTMLTextAreaElement; reason.value = 'Say where it is saved'; reason.dispatchEvent(new Event('input')); fixture.detectChanges();
    click('Record decision');
    expect(decision).toHaveBeenCalledWith(expect.objectContaining({ decision: 'CHANGES_REQUESTED', quote: 'Scenario: Download' }));
    fixture.componentRef.setInput('threads', [thread({ requirement: 'Export', quote: 'Scenario: Download' })]); fixture.detectChanges();
    expect(el().querySelector('.scenario-grid .thread-marker')?.textContent).toBe('1');
  });
  it('Ask a question about a requirement', () => {
    const start = vi.fn(); fixture.componentInstance.startDiscussion.subscribe(start);
    fixture.componentRef.setInput('historyState', 'ready'); fixture.componentRef.setInput('history', []); fixture.componentRef.setInput('threads', []); fixture.detectChanges();
    select('Profile'); (el().querySelector('#tab-discussion') as HTMLButtonElement).click(); fixture.detectChanges();
    const box = el().querySelector('.discussion-start textarea') as HTMLTextAreaElement; box.value = 'Does this cover refunds?'; box.dispatchEvent(new Event('input')); fixture.detectChanges();
    click('Start discussion');
    expect(start).toHaveBeenCalledWith({ requirement: review.requirements[0], body: 'Does this cover refunds?', mentions: [] });
    const started = thread({ ref: 'd1', kind: 'DISCUSSION', requestedBy: grace, messages: [{ kind: 'REQUEST', body: 'Does this cover refunds?', author: grace, createdAt: new Date('2026-10-18T12:00:00Z') }] });
    fixture.componentRef.setInput('threads', [started]); fixture.componentRef.setInput('viewerSubject', 'ada'); fixture.detectChanges();
    const card = el().querySelector('.comparison-decision article.thread')!;
    expect(card.textContent).toContain('Grace Hopper started a discussion'); expect(card.textContent).toContain('Discussion'); expect(button('Mark as addressed')).toBeUndefined();
    (el().querySelector('#tab-decision') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(el().querySelector('.requirement-activity li strong')?.textContent?.trim()).toBe('Grace Hopper started a discussion · thread 1');
  });

  describe('Display modes (SP-RV-0043)', () => {
    it('List mode: shows the requirement list only and opens a requirement instead of comparing inline', () => {
      const opened: { path: string; heading: string; thread?: string }[] = [];
      fixture.componentInstance.requirementOpened.subscribe(value => opened.push(value));
      fixture.componentRef.setInput('display', 'list'); fixture.detectChanges();
      expect(el().querySelector('.comparison-main')).toBeNull(); expect(el().querySelector('.comparison-decision')).toBeNull();
      select('Profile');
      expect(opened).toEqual([{ path: delta.path, heading: 'Profile' }]);
    });

    it('List mode: selecting a thread in the drawer opens its requirement with the thread', () => {
      const opened: { path: string; heading: string; thread?: string }[] = [];
      fixture.componentInstance.requirementOpened.subscribe(value => opened.push(value));
      fixture.componentRef.setInput('display', 'list'); fixture.componentRef.setInput('threads', [thread()]); fixture.detectChanges();
      click('1 open'); (el().querySelector('.drawer-list .thread-link') as HTMLButtonElement).click(); fixture.detectChanges();
      expect(opened).toEqual([{ path: delta.path, heading: 'Profile', thread: 't1' }]);
    });

    it('Requirement mode: shows only the selected comparison and hands markers to the page', () => {
      const requests: string[] = [], markers: string[] = [];
      fixture.componentInstance.scenarioRequest.subscribe(value => requests.push(value));
      fixture.componentInstance.markerSelected.subscribe(value => markers.push(value));
      fixture.componentRef.setInput('display', 'requirement'); fixture.componentRef.setInput('initialHeading', 'Profile');
      fixture.componentRef.setInput('threads', [thread({ quote: 'Users SHALL see and edit a profile.' })]); fixture.detectChanges();
      expect(el().querySelector('.comparison-requirements')).toBeNull(); expect(el().querySelector('.comparison-decision')).toBeNull(); expect(el().querySelector('.comparison-hero')).toBeNull();
      expect(el().querySelector('.split-row .added')?.textContent).toContain('Users SHALL see and edit a profile.');
      (el().querySelector('.thread-marker') as HTMLButtonElement).click();
      expect(markers).toEqual(['t1']); expect(requests).toEqual([]);
    });
  });
});
