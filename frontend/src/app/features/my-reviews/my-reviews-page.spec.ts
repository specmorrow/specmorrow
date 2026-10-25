import { ComponentFixture, TestBed } from '@angular/core/testing';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { ResponseError, ReviewApi, type ReviewMentionDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { mentionLink, MyReviewsPage, specLink } from './my-reviews-page';

const mention = (overrides: Partial<ReviewMentionDto> = {}): ReviewMentionDto => ({
  message: 'm1', reason: 'MENTION', author: { subject: 's-otto', displayName: 'Otto' }, createdAt: new Date('2026-10-23T10:00:00Z'), excerpt: 'Ask @ada',
  projectRef: 'project-a', projectName: 'Team project', sourceRepository: 1234, commitSha: 'abc1234', changePath: 'changes/demo',
  path: 'changes/demo/specs/project/spec.md', requirement: 'First', thread: 't1', threadKind: 'DISCUSSION', threadStatus: 'OPEN', outdated: false, ...overrides,
});
const page = (items: ReviewMentionDto[], hasNext = false, total = items.length) =>
  ({ raw: new Response(null, { headers: { 'X-Has-Next-Page': String(hasNext), 'X-Total-Count': String(total) } }), value: async () => items });

describe('SP-RV-0015/SP-RV-0016 My reviews', () => {
  let fixture: ComponentFixture<MyReviewsPage>;
  let list: ReturnType<typeof vi.spyOn>;
  const text = () => (fixture.nativeElement as HTMLElement).textContent!.replace(/\s+/g, ' ');
  const render = async () => { fixture = TestBed.createComponent(MyReviewsPage); await fixture.whenStable(); fixture.detectChanges(); };

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [MyReviewsPage], providers: [{ provide: AuthenticationService, useValue: { user: () => ({ access_token: 'token', profile: { sub: 's-ada' } }), signIn: vi.fn() } }] });
    list = vi.spyOn(ReviewApi.prototype, 'listMyReviewMentionsRaw');
  });

  const host = () => fixture.nativeElement as HTMLElement;
  const rows = () => [...host().querySelectorAll('.review-row')] as HTMLButtonElement[];
  const detail = () => host().querySelector('.my-reviews-detail')!.textContent!.replace(/\s+/g, ' ');
  const choose = async (label: string) => { ([...host().querySelectorAll('[role="tab"]')].find(tab => tab.textContent!.includes(label)) as HTMLButtonElement).click(); fixture.detectChanges(); };

  it('View mentions across projects: author, time, excerpt, context and status as text', async () => {
    list.mockResolvedValue(page([mention({ excerpt: '<b>Ask</b> @ada', threadStatus: 'RESOLVED', outdated: true }), mention({ message: 'm2', projectName: 'Other', pullRequest: 7, threadKind: 'CHANGE_REQUEST' })]));
    await render();
    expect(list).toHaveBeenCalledWith({ page: 0, size: 100 });
    const part = (row: HTMLElement, name: string) => row.querySelector(name)!.textContent!.replace(/\s+/g, ' ').trim();
    expect(rows().map(row => [part(row, '.review-row-meta'), part(row, '.review-row-title'), part(row, '.review-row-who')]))
      .toEqual([['demo · project', 'First', 'Otto mentioned you'], ['PR #7 · project', 'First', 'Otto mentioned you']]);
    expect(rows()[0].textContent).toContain('Resolved'); expect(rows()[0].getAttribute('aria-current')).toBe('true');
    expect(detail()).toContain('Team project / demo / project'); expect(detail()).toContain('Otto mentioned you'); expect(detail()).toContain('<b>Ask</b> @ada'); expect(detail()).toContain('Outdated');
    expect(host().querySelector('.review-excerpt b')).toBeNull();
    expect(host().querySelector('a.review-open')!.getAttribute('aria-label')).toBe('Open the discussion on First in Team project');
    rows()[1].click(); fixture.detectChanges();
    expect(detail()).toContain('Other / demo · PR #7 / project'); expect(host().querySelector('a.review-open')!.textContent).toContain('Open change request');
  });

  it('Requester sees it in My reviews: a change requested on their behalf says so (SP-C-0016)', async () => {
    list.mockResolvedValue(page([mention({ reason: 'REQUESTER', threadKind: 'CHANGE_REQUEST' })]));
    await render();
    expect(text()).toContain('Otto requested a change on your behalf'); expect(text()).not.toContain('Otto mentioned you');
  });

  it('Own change request appears: the caller\'s own request reads as theirs (SP-RV-0054)', async () => {
    list.mockResolvedValue(page([mention({ reason: 'OWN_REQUEST', threadKind: 'CHANGE_REQUEST' })]));
    await render();
    expect(text()).toContain('You requested a change'); expect(text()).not.toContain('Otto');
    expect(host().querySelector('a.review-open')!.textContent).toContain('Open change request');
  });

  it('Change request on my change: a request on a change the caller is requester of says so and has its own tab (SP-RV-0056)', async () => {
    list.mockResolvedValue(page([mention({ reason: 'MY_CHANGE', threadKind: 'CHANGE_REQUEST', requirement: 'Mine' }), mention({ message: 'm2', requirement: 'Mentioned' })]));
    await render();
    expect(text()).toContain('Otto requested a change on your change');
    await choose('On my changes');
    expect(rows().map(row => row.querySelector('.review-row-title')!.textContent)).toEqual(['Mine']);
    expect(host().querySelector('a.review-open')!.textContent).toContain('Open change request');
  });

  it('View mentions across projects: a baseline entry names its spec and the requirement ID stands apart', async () => {
    list.mockResolvedValue(page([mention({ changePath: 'specs/clm/claim', path: 'specs/clm/claim/spec.md', requirement: '`CL-C-0004` Claims are capped' })]));
    await render();
    expect(rows()[0].querySelector('.review-row-meta')!.textContent!.replace(/\s+/g, ' ').trim()).toBe('CL-C-0004 · Baseline · clm/claim');
    expect(host().querySelector('.review-id')!.textContent).toBe('CL-C-0004'); expect(host().querySelector('#review-detail-title')!.textContent).toBe('Claims are capped');
    expect(detail()).toContain('On the baseline specification in Team project.');
  });

  it('View mentions across projects: tabs count each kind, and tabs, status and search narrow the list', async () => {
    list.mockResolvedValue(page([mention({ reason: 'OWN_REQUEST', requirement: 'Own', threadStatus: 'RESOLVED' }), mention({ message: 'm2', requirement: 'Mentioned' }),
      mention({ message: 'm3', reason: 'REQUESTER', requirement: 'Behalf', excerpt: 'Refunds please' })]));
    await render();
    expect([...host().querySelectorAll('[role="tab"]')].map(tab => tab.textContent!.replace(/\s+/g, ' ').trim())).toEqual(['All activity 3', 'Requested by me 1', 'On my changes 0', 'Mentions 1', 'On my behalf 1']);
    await choose('Mentions');
    expect(rows().map(row => row.querySelector('.review-row-title')!.textContent)).toEqual(['Mentioned']); expect(detail()).toContain('Mentioned');
    await choose('All activity');
    const status = host().querySelector('.my-reviews-status select') as HTMLSelectElement; status.value = 'OPEN'; status.dispatchEvent(new Event('change')); fixture.detectChanges();
    expect(rows()).toHaveLength(2);
    const search = host().querySelector('input[type="search"]') as HTMLInputElement; search.value = 'refunds'; search.dispatchEvent(new Event('input')); fixture.detectChanges();
    expect(rows().map(row => row.querySelector('.review-row-title')!.textContent)).toEqual(['Behalf']);
    search.value = 'nothing'; search.dispatchEvent(new Event('input')); fixture.detectChanges();
    expect(text()).toContain('No reviews match these filters.'); expect(host().querySelector('.my-reviews-detail')).toBeNull();
  });

  it('View mentions across projects: entries are grouped by day and can be read oldest first', async () => {
    const today = new Date(); const earlier = new Date(today.getTime() - 3 * 86_400_000);
    list.mockResolvedValue(page([mention({ requirement: 'New', createdAt: today }), mention({ message: 'm2', requirement: 'Old', createdAt: earlier })]));
    await render();
    expect([...host().querySelectorAll('.my-reviews-day')].map(day => day.textContent)).toEqual(['Today', earlier.toLocaleDateString(undefined, { day: 'numeric', month: 'long', year: 'numeric' })]);
    const sort = host().querySelector('.my-reviews-sort') as HTMLSelectElement; sort.value = 'oldest'; sort.dispatchEvent(new Event('change')); fixture.detectChanges();
    expect(rows().map(row => row.querySelector('.review-row-title')!.textContent)).toEqual(['Old', 'New']);
  });

  it('Open a mention in a PR discussion: the link keeps the PR source, thread and message and never names a subject', () => {
    const pr = new URL(mentionLink(mention({ pullRequest: 7, commitSha: 'head7' })), 'https://example.test');
    expect(pr.pathname).toBe('/projects/project-a/changes');
    expect(Object.fromEntries(pr.searchParams)).toEqual({ spec: 'changes/demo/specs/project/spec.md', requirement: 'First', thread: 't1', message: 'm1', pr: '7', head: 'head7', repository: '1234' });
    const baseline = new URL(mentionLink(mention({ changePath: 'specs/project', path: 'specs/project/spec.md' })), 'https://example.test');
    expect(baseline.pathname).toBe('/projects/project-a'); expect(baseline.searchParams.has('pr')).toBe(false);
    expect(pr.href).not.toContain('s-otto');
    const legacy = new URL(mentionLink(mention({ message: undefined })), 'https://example.test');
    expect(legacy.searchParams.has('message')).toBe(false); expect(legacy.searchParams.get('thread')).toBe('t1');
  });

  it('Open an entry: a plain click navigates inside the workspace, to the discussion or to the specification', async () => {
    list.mockResolvedValue(page([mention()]));
    await render();
    const opened = vi.fn(); fixture.componentInstance.navigate.subscribe(opened);
    (host().querySelector('a.review-open') as HTMLAnchorElement).click();
    (host().querySelector('a.review-spec') as HTMLAnchorElement).click();
    expect(opened.mock.calls).toEqual([[mentionLink(mention())], [specLink(mention())]]);
    expect(new URL(specLink(mention()), 'https://example.test').searchParams.has('thread')).toBe(false);
  });

  it('No mentions or failed loading: an explicit empty state, or an error with Retry', async () => {
    list.mockResolvedValueOnce(page([]));
    await render();
    expect(text()).toContain('Nothing to review'); expect(text()).toContain('Change requests you raise');
    list.mockRejectedValueOnce(new Error('down')).mockResolvedValueOnce(page([mention()]));
    await render();
    expect(text()).toContain('Your reviews could not be loaded'); expect(text()).not.toContain('Nothing to review');
    ([...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].find(item => item.textContent!.includes('Retry')) as HTMLButtonElement).click();
    await fixture.whenStable(); fixture.detectChanges();
    expect(text()).toContain('Ask @ada');
  });

  it('Session expires or user leaves: sign-in is offered and a late answer is ignored', async () => {
    list.mockRejectedValueOnce(new ResponseError(new Response(null, { status: 401 })));
    await render();
    expect(text()).toContain('Your session has expired');
    let finish!: (value: ReturnType<typeof page>) => void;
    list.mockReturnValueOnce(new Promise(resolve => { finish = resolve; }));
    fixture = TestBed.createComponent(MyReviewsPage); fixture.detectChanges();
    fixture.destroy();
    finish(page([mention()])); await Promise.resolve();
    expect(fixture.componentInstance['mentions']()).toEqual([]);
  });

  it('Page through a long list: newer and older pages with the page count', async () => {
    list.mockResolvedValueOnce(page([mention()], true, 150)).mockResolvedValueOnce(page([mention({ message: 'm101' })], false, 150));
    await render();
    expect(text()).toContain('Page 1 of 2');
    ([...(fixture.nativeElement as HTMLElement).querySelectorAll('button')].find(item => item.textContent!.includes('Older')) as HTMLButtonElement).click();
    await fixture.whenStable(); fixture.detectChanges();
    expect(list).toHaveBeenLastCalledWith({ page: 1, size: 100 }); expect(text()).toContain('Page 2 of 2');
  });
});
