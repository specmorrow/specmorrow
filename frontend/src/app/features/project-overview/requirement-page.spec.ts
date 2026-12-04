import { ComponentFixture, TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it } from 'vitest';
import type { ChangeRequestThreadDto, DecisionEventDto, RequirementReviewDto } from '@core/api/generated';
import { By } from '@angular/platform-browser';
import { RequirementDecisionPanel } from './requirement-decision-panel';
import { RequirementPage } from './requirement-page';

const ada = { subject: 'sub-a', displayName: 'Ada Lovelace' };
const path = 'specs/account/spec.md';
const requirement = { title: 'Profile', id: '', heading: 'Profile', blocks: [{ html: '<p>The system SHALL save.</p>' }], scenarios: [] };
const review: RequirementReviewDto = { path, requirement: 'Profile', contentVersion: 10, contentHash: 'h', decision: 'APPROVED', decidedBy: ada, decidedAt: new Date('2026-10-20') };
const approval = (version: number): DecisionEventDto =>
  ({ path, requirement: 'Profile', contentVersion: version, decision: 'APPROVED', decidedBy: ada, decidedAt: new Date(Date.UTC(2026, 9, version)), current: version === 10 });
const discussion: ChangeRequestThreadDto = { ref: 't1', kind: 'DISCUSSION', path, requirement: 'Profile', contentVersion: 9, status: 'RESOLVED', outdated: true, requestedBy: ada, requestedAt: new Date('2026-10-09T10:00:00Z'),
  messages: [{ kind: 'REQUEST', body: 'Why?', author: ada, createdAt: new Date('2026-10-09T10:00:00Z') }, { kind: 'REPLY', body: 'Because.', author: ada, createdAt: new Date('2026-10-09T11:00:00Z') }] };

describe('RequirementPage (SP-RV-0039, SP-RV-0042)', () => {
  let fixture: ComponentFixture<RequirementPage>;
  const page = () => fixture.nativeElement as HTMLElement;
  const rows = () => [...page().querySelectorAll('.version-entry')].map(item => item.textContent!.replace(/\s+/g, ' ').trim());
  const current = () => page().querySelector('.current-version')!.textContent!.replace(/\s+/g, ' ').trim();
  const button = (label: string) => [...page().querySelectorAll('button')].find(item => item.textContent!.trim() === label) as HTMLButtonElement;

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [RequirementPage] });
    fixture = TestBed.createComponent(RequirementPage);
    fixture.componentRef.setInput('specName', 'account');
    fixture.componentRef.setInput('requirement', requirement);
    fixture.componentRef.setInput('heading', 'Profile');
    fixture.componentRef.setInput('review', review);
    fixture.componentRef.setInput('events', Array.from({ length: 10 }, (_, index) => approval(10 - index)));
    fixture.componentRef.setInput('eventsState', 'ready');
    fixture.componentRef.setInput('threads', [discussion]);
    fixture.detectChanges();
  });

  it('Show a long history: three newest versions, current expanded, older behind one action', () => {
    expect(rows()).toHaveLength(3);
    expect(current()).toBe('Current baseline'); expect(rows()[2]).toContain('Earlier text'); expect(rows().join(' ')).not.toMatch(/Text v\d/);
    expect(page().querySelectorAll('.version-row')[0].getAttribute('aria-expanded')).toBe('true');
    expect(page().querySelectorAll('.version-row')[1].getAttribute('aria-expanded')).toBe('false');
    button('Show 7 older versions').click(); fixture.detectChanges();
    expect(rows()).toHaveLength(10);
  });

  it('Filter the history: Decisions lists only decisions and Discussions lists the threads apart (SP-RV-0039)', () => {
    (page().querySelectorAll('.version-row')[1] as HTMLButtonElement).click(); fixture.detectChanges();
    const events = [...page().querySelectorAll('.version-event')].map(item => item.textContent!.replace(/\s+/g, ' ').trim());
    expect(events).toHaveLength(2); expect(events.every(item => item.includes('approved'))).toBe(true);
    expect(page().querySelector('.requirement-page-history')!.textContent).not.toMatch(/started a discussion|replied/);
    expect(page().querySelector('.requirement-page-threads h2')!.textContent).toContain('Discussions');
  });

  it('Show resolved discussions: resolved threads sit behind a toggle after the open ones (SP-RV-0038)', () => {
    const open = { ...discussion, ref: 't2', status: 'OPEN' as const, contentVersion: 10 };
    fixture.componentRef.setInput('threads', [discussion, open]); fixture.detectChanges();
    const cards = () => [...page().querySelectorAll('.thread-card')].map(item => item.textContent!.replace(/\s+/g, ' ').trim());
    expect(cards()).toHaveLength(1); expect(cards()[0]).toContain('Open');
    [...page().querySelectorAll('button')].find(item => item.textContent!.includes('1 resolved'))!.click(); fixture.detectChanges();
    expect(cards()).toHaveLength(2); expect(cards()[1]).toContain('Resolved'); expect(cards()[1]).toContain('on earlier text');
  });

  it('Change request links to its thread: the decision names its thread and selects it (SP-RV-0009)', () => {
    const at = new Date(Date.UTC(2026, 9, 10, 9));
    const request: ChangeRequestThreadDto = { ...discussion, ref: 't3', kind: 'CHANGE_REQUEST', status: 'OPEN', contentVersion: 10, requestedAt: at, messages: [{ kind: 'REQUEST', body: 'Say which', author: ada, createdAt: at }] };
    fixture.componentRef.setInput('events', [{ ...approval(10), decision: 'CHANGES_REQUESTED', decidedAt: at }]);
    fixture.componentRef.setInput('threads', [discussion, request]); fixture.detectChanges();
    let selected: unknown; fixture.componentInstance.selectionChange.subscribe(value => selected = value);
    button('thread 2').click();
    expect(selected).toEqual({ thread: 't3' });
  });

  it('Superseded decision: earlier versions are labelled and resolved threads stay out of the open rows', () => {
    (page().querySelectorAll('.version-row')[1] as HTMLButtonElement).click(); fixture.detectChanges();
    expect(page().querySelectorAll('.version-detail')[1].textContent).toContain('Superseded');
    expect(page().querySelectorAll('.version-detail')[0].textContent).not.toContain('Superseded');
    expect(page().querySelectorAll('.thread-card')).toHaveLength(0);
  });

  it('Threads cannot be loaded: offers retry and keeps the current outcome (SP-RV-0038)', () => {
    let retried = 0; fixture.componentInstance.retry.subscribe(() => retried++);
    fixture.componentRef.setInput('threads', null); fixture.componentRef.setInput('threadsError', 'Threads are unavailable.'); fixture.detectChanges();
    button('Retry').click();
    expect(retried).toBe(1);
    expect(page().querySelector('.requirement-status')!.textContent).toContain('Approved');
  });

  it('Header shows the outcome only: no decider, time, labels or reason under the title; Versions keeps them (SP-RV-0038)', () => {
    const imported = { importSource: 'openspec-review-artifact', externalDecidedAt: new Date('2026-09-02'), carriedForward: true };
    fixture.componentRef.setInput('review', { ...review, ...imported, reason: 'Looks right' });
    fixture.componentRef.setInput('events', [{ ...approval(10), ...imported, reason: 'Looks right' }]); fixture.detectChanges();
    const status = page().querySelector('.requirement-status')!.textContent!.replace(/\s+/g, ' ');
    expect(status).toContain('Approved'); expect(status).not.toMatch(/by Ada|imported|carried forward/);
    expect(page().querySelector('.requirement-page-title time, .requirement-page-title .requirement-page-reason')).toBeNull();
    expect(page().querySelector('.version-event')!.textContent).toMatch(/Ada Lovelace approved.*imported from openspec-review-artifact.*carried forward from earlier text/s);
  });

  it('Header links a change request to its discussion: the link opens its thread instead of the reason (SP-RV-0038)', () => {
    const at = new Date(Date.UTC(2026, 9, 10, 9));
    const request: ChangeRequestThreadDto = { ...discussion, ref: 't3', kind: 'CHANGE_REQUEST', status: 'OPEN', contentVersion: 10, requestedAt: at, messages: [{ kind: 'REQUEST', body: 'Say which', author: ada, createdAt: at }] };
    fixture.componentRef.setInput('review', { ...review, decision: 'CHANGES_REQUESTED', reason: 'Say which', decidedAt: at });
    fixture.componentRef.setInput('events', [{ ...approval(10), decision: 'CHANGES_REQUESTED', decidedAt: at }]);
    fixture.componentRef.setInput('threads', [discussion, request]); fixture.detectChanges();
    expect(page().querySelector('.requirement-page-title')!.textContent).not.toContain('Say which');
    let selected: unknown; fixture.componentInstance.selectionChange.subscribe(value => selected = value);
    button('view discussion').click();
    expect(selected).toEqual({ thread: 't3' });
  });

  it('Header without a thread: an approval or a change request without its thread shows no discussion link (SP-RV-0038)', () => {
    expect(button('view discussion')).toBeUndefined();
    fixture.componentRef.setInput('review', { ...review, decision: 'CHANGES_REQUESTED', reason: 'Say which' });
    fixture.componentRef.setInput('events', [{ ...approval(10), decision: 'CHANGES_REQUESTED' }]); fixture.detectChanges();
    expect(button('view discussion')).toBeUndefined();
  });

  it('No open changes: the status line and the tab say no open change touches the requirement (SP-RV-0045)', () => {
    expect(page().querySelector('.requirement-status')!.textContent).toContain('no open changes');
    expect(page().querySelector('#panel-changes')!.textContent).toContain('No open change touches this requirement.');
  });

  it('Requirement without activity: the ID stands apart from the title and the status line says what is missing (SP-RV-0038)', () => {
    fixture.componentRef.setInput('requirement', { ...requirement, id: 'PB-PC-0007', title: 'A premium is pro-rated' });
    fixture.componentRef.setInput('review', { ...review, decision: 'PENDING', decidedBy: undefined, decidedAt: undefined });
    fixture.componentRef.setInput('threads', []); fixture.detectChanges();
    expect(page().querySelector('h1')!.textContent!.trim()).toBe('A premium is pro-rated');
    expect(page().querySelector('.requirement-page-nav code')!.textContent).toBe('PB-PC-0007');
    expect(page().querySelector('.requirement-status')!.textContent!.replace(/\s+/g, ' ')).toMatch(/Needs a decision.*no open changes.*no discussions/);
  });

  it('Open a thread from its marker: the selection opens the Discussions tab (SP-RV-0051)', () => {
    const tab = (id: string) => page().querySelector(`#panel-${id}`)!.hasAttribute('hidden');
    expect(tab('requirement')).toBe(false); expect(tab('discussions')).toBe(true);
    fixture.componentRef.setInput('selection', { thread: 't1' }); fixture.detectChanges();
    expect(tab('discussions')).toBe(false); expect(tab('requirement')).toBe(true);
    expect(page().querySelector('#panel-discussions app-change-request-thread')).not.toBeNull();
    expect(page().querySelector('#panel-discussions .thread-card + .thread-inline app-change-request-thread')).not.toBeNull();
    expect([...page().querySelectorAll('#panel-discussions button')].some(item => item.textContent!.includes('Back'))).toBe(false);
    let selected: unknown = 'unset'; fixture.componentInstance.selectionChange.subscribe(value => selected = value);
    (page().querySelector('.thread-card[aria-expanded="true"]') as HTMLButtonElement).click();
    expect(selected).toBeNull();
    fixture.componentRef.setInput('selection', { draft: 'CHANGES_REQUESTED' }); fixture.detectChanges();
    expect(tab('requirement')).toBe(false);
    expect(page().querySelector('#panel-requirement ds-dialog dialog[open] app-requirement-decision-panel')).not.toBeNull();
  });

  it('Switch requirement: another requirement opens on the Requirement tab (SP-RV-0051)', () => {
    const hidden = (id: string) => page().querySelector(`#panel-${id}`)!.hasAttribute('hidden');
    (page().querySelector('#tab-discussions') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(hidden('discussions')).toBe(false);
    fixture.componentRef.setInput('heading', 'Another requirement'); fixture.detectChanges();
    expect(hidden('requirement')).toBe(false); expect(hidden('discussions')).toBe(true);
  });

  it('Review inside a change: only the Requirement and Discussions tabs, and a version selection stays on the requirement', () => {
    fixture.componentRef.setInput('operation', 'MODIFIED'); fixture.detectChanges();
    expect([...page().querySelectorAll('[role="tab"]')].map(item => item.id)).toEqual(['tab-requirement', 'tab-discussions']);
    expect(page().querySelector('.requirement-status')!.textContent).not.toContain('open change');
    fixture.componentRef.setInput('selection', { version: 1 }); fixture.detectChanges();
    expect(page().querySelector('#panel-requirement')!.hasAttribute('hidden')).toBe(false);
  });

  it('View a message containing markup: mentions are highlighted, markup stays text and a linked message is marked (SP-C-0015, SP-RV-0016)', () => {
    const mention = { subject: 'sub-b', username: 'grace', displayName: 'Grace Hopper', start: 20, end: 26 };
    fixture.componentRef.setInput('threads', [{ ...discussion, status: 'OPEN', messages: [discussion.messages[0],
      { kind: 'REPLY', ref: 'm2', body: '<script>x</script>, @grace', mentions: [mention], author: ada, createdAt: new Date('2026-10-09T11:00:00Z') }] }]);
    fixture.componentRef.setInput('focusMessage', 'm2');
    fixture.componentRef.setInput('selection', { thread: 't1' }); fixture.detectChanges();
    const reply = page().querySelector('[data-message="m2"]')!;
    expect(reply.classList).toContain('focused');
    expect(reply.querySelector('strong.mention')!.textContent).toBe('@grace');
    expect(reply.querySelector('script')).toBeNull(); expect(reply.textContent).toContain('<script>x</script>');
  });

  it('Request on behalf of a teammate: the header names who entered it and both people may resolve (SP-C-0016)', () => {
    const grace = { subject: 'sub-g', displayName: 'Grace Hopper' };
    fixture.componentRef.setInput('viewerSubject', ada.subject); fixture.componentRef.setInput('canDecide', true);
    fixture.componentRef.setInput('threads', [{ ...discussion, kind: 'CHANGE_REQUEST', status: 'OPEN', requestedBy: grace, enteredBy: ada }]);
    fixture.componentRef.setInput('selection', { thread: 't1' }); fixture.detectChanges();
    const thread = page().querySelector('app-change-request-thread')!;
    expect(thread.textContent).toContain('Grace Hopper requested a change'); expect(thread.textContent).toContain('entered by Ada Lovelace');
    expect([...thread.querySelectorAll('button')].some(item => item.textContent!.trim() === 'Resolve')).toBe(true);
  });

  it('Choose a requester in the workspace: Request change sends the chosen member, other outcomes never do (SP-C-0017)', () => {
    const emitted: unknown[] = []; fixture.componentInstance.decision.subscribe(value => emitted.push(value));
    fixture.componentRef.setInput('selection', { draft: 'CHANGES_REQUESTED' }); fixture.detectChanges();
    const panel = fixture.debugElement.query(By.directive(RequirementDecisionPanel)).componentInstance as unknown as Record<string, { set(value: unknown): void }>;
    expect(page().querySelector('app-member-picker')).not.toBeNull();
    panel['requester'].set({ subject: 'sub-g', username: 'grace', displayName: 'Grace Hopper' }); panel['reason'].set('Grace wants dates');
    fixture.detectChanges(); (page().querySelector('.requirement-decision-form button[type="submit"]') as HTMLButtonElement).click();
    expect(emitted[0]).toEqual(expect.objectContaining({ decision: 'CHANGES_REQUESTED', reason: 'Grace wants dates', requester: 'sub-g' }));
    panel['requester'].set({ subject: 'sub-g', username: 'grace', displayName: 'Grace Hopper' }); panel['choice'].set('REJECTED'); panel['reason'].set('No');
    fixture.detectChanges(); expect(page().querySelector('app-member-picker')).toBeNull();
    (page().querySelector('.requirement-decision-form button[type="submit"]') as HTMLButtonElement).click();
    expect(emitted[1]).not.toHaveProperty('requester');
  });

  it('Count opens its tab: the open discussions in the status line select Discussions (SP-RV-0038)', () => {
    fixture.componentRef.setInput('threads', [{ ...discussion, status: 'OPEN' }]); fixture.detectChanges();
    button('1 open discussion').click(); fixture.detectChanges();
    expect(page().querySelector('#panel-discussions')!.hasAttribute('hidden')).toBe(false);
  });

  it('See what changed from the previous version, or that the earlier text is not saved', () => {
    fixture.componentRef.setInput('versions', [{ contentVersion: 10, current: true, text: 'The system SHALL save.\nIt SHALL log.', changes: [] }, { contentVersion: 9, current: false, text: 'The system SHALL save.', changes: [] }]);
    fixture.detectChanges();
    const compare = (index: number) => (page().querySelectorAll('.requirement-page-history .version-compare')[index] as HTMLButtonElement).click();
    compare(0); fixture.detectChanges();
    const dialog = page().querySelector('ds-dialog dialog')!;
    expect(dialog.hasAttribute('open')).toBe(true);
    // Same setup as the change comparison: side by side by paragraph, unchanged rows hidden.
    expect([...dialog.querySelectorAll('ds-segmented button')].map(item => [item.textContent, item.getAttribute('aria-pressed')])).toEqual([['Side by side', 'true'], ['Unified', 'false'], ['Rendered', 'false']]);
    expect(dialog.querySelector<HTMLInputElement>('.comparison-toolbar input[type="checkbox"]')!.checked).toBe(true);
    expect([...dialog.querySelectorAll('.split-diff .added')].map(item => item.textContent)).toEqual(['The system SHALL save.\nIt SHALL log.']);
    (dialog.querySelectorAll('ds-segmented button')[2] as HTMLButtonElement).click(); fixture.detectChanges();
    expect([...dialog.querySelectorAll('.rendered-diff > div')].map(item => [item.getAttribute('data-kind'), item.textContent!.trim()])).toEqual([['same', 'The system SHALL save.'], ['added', 'It SHALL log.']]);
    dialog.querySelector<HTMLButtonElement>('.ds-dialog__close')!.click(); fixture.detectChanges();
    expect(dialog.hasAttribute('open')).toBe(false);
    compare(1); fixture.detectChanges();
    expect(page().textContent).toContain('The earlier text is not saved');
  });

  it('See what changed in the scenarios apart from the requirement text, as on the change page', () => {
    const text = (rule: string, scenario: string) => `### Requirement: Save\n${rule}\n\n#### Scenario: Kept\n- WHEN saved\n- THEN stored\n${scenario}`;
    fixture.componentRef.setInput('versions', [
      { contentVersion: 10, current: true, text: text('The system SHALL save.', '\n#### Scenario: Logged\n- THEN a log line is written'), changes: [] },
      { contentVersion: 9, current: false, text: text('The system SHALL store.', ''), changes: [] },
    ]);
    fixture.detectChanges();
    (page().querySelector('.requirement-page-history .version-compare') as HTMLButtonElement).click(); fixture.detectChanges();
    const dialog = page().querySelector('ds-dialog dialog')!;
    expect([...dialog.querySelectorAll('.split-diff .added')].map(item => item.textContent)).toEqual(['The system SHALL save.']);
    expect(dialog.querySelector('.split-diff')!.textContent).not.toContain('Scenario');
    expect(dialog.querySelector('.scenario-changes header span')!.textContent).toBe('1 unchanged · 0 changed · 1 added · 0 removed');
    expect([...dialog.querySelectorAll('.scenario-grid article')].map(item => [item.className, item.querySelector('strong')!.textContent])).toEqual([['added', 'Logged']]);
  });

  it('See which change produced a version (SP-RV-0046): the row names it and selecting it opens the change', () => {
    const applied = { key: 'changes/archive/2026-10-12-log', name: '2026-10-12-log', applied: true, operation: 'MODIFIED', date: '2026-10-12' };
    fixture.componentRef.setInput('changes', [applied]);
    fixture.componentRef.setInput('versions', [{ contentVersion: 10, current: true, changes: [
      { path: 'changes/archive/2026-10-12-log', name: '2026-10-12-log', applied: true, operation: 'MODIFIED' },
      { path: 'changes/archive/2026-10-01-save', name: '2026-10-01-save', applied: true, operation: 'ADDED' }] }]);
    fixture.detectChanges();
    let opened: unknown;
    fixture.componentInstance.changeOpened.subscribe(change => opened = change);
    expect(rows()[0]).toMatch(/^2026-10-12 ?Open archived review → ?2026-10-12-log/);
    expect(page().querySelector('.version-detail')!.textContent).toMatch(/Modified ?\+1/);
    expect(page().querySelector('[aria-label="Other changes that produced this text"]')!.textContent).toContain('2026-10-01-save');
    (page().querySelector('#tab-versions') as HTMLButtonElement).click(); fixture.detectChanges();
    (page().querySelector('.version-entry') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(opened).toEqual(applied);
    expect(page().querySelector('#panel-requirement')!.hasAttribute('hidden')).toBe(false);
  });

  it('Version without a change (SP-RV-0046): says so and still lists its decisions; no change names while versions are unavailable', () => {
    expect(rows()[0]).not.toContain('Open archived review');
    expect(page().textContent).not.toContain('No change found for this text.');
    fixture.componentRef.setInput('versions', [{ contentVersion: 10, current: true, changes: [] }]);
    fixture.detectChanges();
    expect(page().textContent).toContain('No change found for this text.');
    expect(page().querySelectorAll('.version-events li').length).toBeGreaterThan(0);
  });

  it('See a direct edit (SP-RV-0048): the row shows date, short SHA and "Edited directly"', () => {
    fixture.componentRef.setInput('versions', [{ contentVersion: 10, current: true, changes: [], commit: { sha: '0123456789abcdef0123456789abcdef01234567', committedAt: new Date('2026-10-02T12:00:00Z') } }]);
    fixture.detectChanges();
    expect(rows()[0]).toMatch(/^2026-10-02 ?Edited directly/); expect(page().querySelector('.version-detail')!.textContent).toContain('0123456');
    expect(page().textContent).not.toContain('No change found for this text.');
  });

  it('See the merge of a version (SP-RV-0048): the row shows merge date, pull request and change', () => {
    fixture.componentRef.setInput('changes', [{ key: 'changes/archive/2026-10-09-family', name: '2026-10-09-family', applied: true, operation: 'MODIFIED', date: '2026-10-09' }]);
    fixture.componentRef.setInput('versions', [{ contentVersion: 10, current: true, commit: { sha: 'abcdef0123456789abcdef0123456789abcdef01', committedAt: new Date('2026-10-10T12:00:00Z'), pullRequest: 161 },
      changes: [{ path: 'changes/archive/2026-10-09-family', name: '2026-10-09-family', applied: true, operation: 'MODIFIED' }] }]);
    fixture.detectChanges();
    expect(rows()[0]).toMatch(/^2026-10-10 ?Open archived review → ?2026-10-09-family/); expect(page().querySelector('.version-detail')!.textContent).toMatch(/Modified ?PR #161/);
    expect(rows()[0]).not.toContain('Edited directly');
  });

  it('Versions without decisions are listed from v1 (SP-RV-0035)', () => {
    fixture.componentRef.setInput('events', []);
    fixture.componentRef.setInput('versions', [{ contentVersion: 10, current: true, changes: [] }, { contentVersion: 9, current: false, changes: [] }, { contentVersion: 8, current: false, changes: [] }]);
    fixture.detectChanges();
    expect(rows()).toHaveLength(3);
  });

  it('Initial version (SP-RV-0048): the version that first added the requirement says so', () => {
    fixture.componentRef.setInput('versions', [{ contentVersion: 10, current: true, changes: [], commit: { sha: 'fedcba9876543210fedcba9876543210fedcba98', committedAt: new Date('2026-09-04T12:00:00Z'), pullRequest: 3, initial: true } }]);
    fixture.detectChanges();
    expect(rows()[0]).toMatch(/^2026-09-04 ?Initial version/); expect(page().querySelector('.version-detail')!.textContent).toContain('PR #3');
  });
});
