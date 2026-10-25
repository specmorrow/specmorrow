import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi, type MockInstance } from 'vitest';
import { GitHubApi, OpenSpecApi, OpenSpecPullRequestApi, ProjectApi, ResponseError, ReviewApi, type ChangePullRequestDto, type ChangeReviewSummaryDto, type ProjectDto, type RequirementReviewDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { LoadingStatus } from '@shared/ui/spinner/loading-status';
import { AnalyticsPage } from './analytics-page';

const projects: ProjectDto[] = [
  { internalRef: 'p1', name: 'Alpha', canManage: false, member: true },
  { internalRef: 'p2', name: 'Beta', canManage: false, member: true },
];
const denied = (status: number) => new ResponseError(new Response(null, { status }));
const snapshot = (sha: string) => ({ sourceCommitSha: sha, repositoryId: 42, defaultBranch: 'main', contentHash: 'h', syncedAt: new Date('2026-10-15T12:00:00Z'), fileCount: 1 });
const requirement = (name: string, decision: RequirementReviewDto['decision'], actor?: string): RequirementReviewDto => ({
  path: 'changes/c/specs/review/spec.md', requirement: name, contentVersion: 1, contentHash: name, decision,
  ...(actor ? { decidedBy: { subject: `sub-${actor}`, displayName: actor }, decidedAt: new Date('2026-10-16T00:00:00Z') } : {}),
});
const change = (changePath: string, requirements: RequirementReviewDto[]): ChangeReviewSummaryDto => ({
  changePath, name: changePath, status: 'IN_REVIEW', total: 0, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 0, capabilities: [], requirements,
});
const pr = (number: number, state: ChangePullRequestDto['state'], changeName: string): ChangePullRequestDto => ({
  number, title: `PR ${number}`, url: '', draft: false, state, headSha: `head-${number}`, headRef: 'h', baseRef: 'main', headRepositoryId: 42, repositoryId: 42,
  updatedAt: new Date('2026-10-16T00:00:00Z'), files: [{ path: `changes/${changeName}/proposal.md`, content: '', archived: false, contentHash: 'x' }],
});
function deferred<T>() {
  let resolve!: (value: T) => void, reject!: (error: unknown) => void;
  const promise = new Promise<T>((done, fail) => { resolve = done; reject = fail; });
  return { promise, resolve, reject };
}

describe('AnalyticsPage scenarios', () => {
  let fixture: ComponentFixture<AnalyticsPage>;
  let listProjects: ReturnType<typeof vi.spyOn>;
  let snapshots: MockInstance<OpenSpecApi['listOpenSpecSnapshots']>;
  let pullRequests: ReturnType<typeof vi.spyOn>;
  let connection: ReturnType<typeof vi.spyOn>;
  let reviews: MockInstance<ReviewApi['listChangeReviews']>;
  let specReviews: MockInstance<ReviewApi['listBaselineReviews']>;
  let syncSnapshot: ReturnType<typeof vi.spyOn>;
  let syncPrs: ReturnType<typeof vi.spyOn>;
  const signIn = vi.fn();
  const text = () => fixture.nativeElement.textContent as string;
  const cards = () => [...fixture.nativeElement.querySelectorAll('.analytics-card-value')].map((item) => item.textContent.trim());
  async function render() {
    fixture = TestBed.createComponent(AnalyticsPage);
    await settle();
  }
  async function settle() {
    await vi.waitFor(() => { fixture.detectChanges(); expect(text()).not.toContain('Loading review progress'); });
  }
  function choose(ref: string) {
    const select = fixture.nativeElement.querySelector('#analytics-scope') as HTMLSelectElement;
    select.value = ref; select.dispatchEvent(new Event('change')); fixture.detectChanges();
  }

  beforeEach(() => {
    TestBed.configureTestingModule({ imports: [AnalyticsPage], providers: [{ provide: AuthenticationService, useValue: { user: () => ({ access_token: 'token' }), signIn } }] });
    listProjects = vi.spyOn(ProjectApi.prototype, 'listProjects').mockResolvedValue(projects);
    snapshots = vi.spyOn(OpenSpecApi.prototype, 'listOpenSpecSnapshots').mockImplementation(async ({ ref }) => [snapshot(`base-${ref}`)]);
    pullRequests = vi.spyOn(OpenSpecPullRequestApi.prototype, 'listOpenSpecChangePullRequests').mockResolvedValue({ available: true, lastSuccessfulAt: new Date('2026-10-16T09:00:00Z'), pullRequests: [] });
    connection = vi.spyOn(GitHubApi.prototype, 'getGitHubConnection').mockResolvedValue({ connected: true });
    reviews = vi.spyOn(ReviewApi.prototype, 'listChangeReviews').mockResolvedValue([]);
    specReviews = vi.spyOn(ReviewApi.prototype, 'listBaselineReviews').mockImplementation(async ({ ref }) => ref === 'p1'
      ? [change('specs/review', [requirement('a1', 'APPROVED', 'Ann'), requirement('a2', 'APPROVED', 'Ann'), requirement('r', 'REJECTED', 'Bo'), requirement('cr', 'CHANGES_REQUESTED', 'Bo'), requirement('p1', 'PENDING'), requirement('p2', 'PENDING')])]
      : [change('specs/review', [requirement('b1', 'APPROVED', 'Cy')])]);
    syncSnapshot = vi.spyOn(OpenSpecApi.prototype, 'syncOpenSpecSnapshot');
    syncPrs = vi.spyOn(OpenSpecPullRequestApi.prototype, 'syncOpenSpecChangePullRequests');
  });
  afterEach(() => { TestBed.resetTestingModule(); vi.restoreAllMocks(); signIn.mockReset(); });

  it('SP-RV-0011 Open and revisit analytics: loads All accessible projects from saved reads only', async () => {
    await render();

    expect((fixture.nativeElement.querySelector('#analytics-scope') as HTMLSelectElement).value).toBe('');
    expect(fixture.nativeElement.querySelector('label[for="analytics-scope"]')).toBeTruthy();
    expect(cards()).toEqual(['3', '2', '2', '5', '7']);
    expect(syncSnapshot).not.toHaveBeenCalled(); expect(syncPrs).not.toHaveBeenCalled();
  });

  it('SP-RV-0011 Select an individual project: figures and reviewers reflect only that project', async () => {
    await render();
    choose('p2'); await settle();

    expect(cards()).toEqual(['1', '0', '0', '1', '1']);
    expect([...fixture.nativeElement.querySelectorAll('.analytics-bar-name')].map((item) => item.textContent)).toEqual(['Cy']);
  });

  it('SP-RV-0011 Apply project access: only caller-scoped projects are offered and read', async () => {
    listProjects.mockResolvedValue([projects[1]]);
    await render();

    expect([...fixture.nativeElement.querySelectorAll('#analytics-scope option')].map((item) => item.textContent)).toEqual(['All accessible projects', 'Beta']);
    expect(snapshots.mock.calls.map(([request]) => request.ref)).toEqual(['p2']);
  });

  it('SP-RV-0011 Count the current baseline: figures come from the latest snapshot only', async () => {
    listProjects.mockResolvedValue([projects[0]]);
    snapshots.mockResolvedValue([snapshot('old'), { ...snapshot('new'), syncedAt: new Date('2026-10-20T12:00:00Z') }]);
    reviews.mockResolvedValue([change('changes/c', [requirement('in-change', 'APPROVED', 'Ann')])]);
    await render();

    expect(specReviews.mock.calls.map(([request]) => request.commitSha)).toEqual(['new']);
    expect(cards()).toEqual(['2', '2', '2', '4', '6']);
  });

  it('SP-RV-0011 Select current active sources: PR copies replace the baseline change and closed PRs are excluded', async () => {
    listProjects.mockResolvedValue([projects[0]]);
    pullRequests.mockResolvedValue({ available: true, pullRequests: [pr(12, 'OPEN', 'c'), pr(13, 'OPEN', 'c'), pr(14, 'CLOSED', 'c')] });
    reviews.mockImplementation(async ({ pullRequest }) => pullRequest
      ? [change('changes/c', [requirement('same', 'PENDING')])]
      : [change('changes/c', [requirement('base', 'APPROVED', 'Ann')]), change('changes/other', [requirement('kept', 'PENDING')])]);
    await render();

    expect(reviews.mock.calls.map(([request]) => request.pullRequest ?? null)).toEqual([null, 12, 13]);
    expect(cards()).toEqual(['2', '2', '2', '4', '6']);
    expect(fixture.nativeElement.querySelector('.analytics-open-changes').textContent).toMatch(/In open changes\s*3.*Without a decision\s*3/s);
    expect(fixture.nativeElement.querySelector('.analytics-sources')).toBeNull();
    expect([...fixture.nativeElement.querySelectorAll('h2')].at(-1).textContent).toBe('Reviewers');
  });

  it('SP-RV-0011 Display retained and stale source data with provenance', async () => {
    listProjects.mockResolvedValue([projects[0]]);
    connection.mockResolvedValue({ connected: false });
    pullRequests.mockResolvedValue({ available: true, error: 'GitHub unavailable', lastSuccessfulAt: new Date('2026-10-14T09:00:00Z'), pullRequests: [pr(12, 'OPEN', 'c')] });
    await render();

    expect(text()).toContain('Commit base-p1');
    expect(fixture.nativeElement.querySelectorAll('[role="alert"]')).toHaveLength(2);
    expect(fixture.nativeElement.querySelector('.analytics-sources')).toBeNull();
    expect(text()).toContain('Repository disconnected; showing the retained saved snapshot.');
    expect(text()).toContain('PR discovery last failed (GitHub unavailable)');
    expect(text()).toContain('PR #12');
  });

  it('SP-RV-0012 No current requirements: never-imported sources show zeros and explanations', async () => {
    snapshots.mockResolvedValue([]);
    await render();

    expect(cards()).toEqual(['0', '0', '0', '0', '0']);
    expect(text()).toContain('0% of requirements have a decision');
    expect(text()).toContain('No baseline requirements.');
    expect(text()).toContain('No requirements in open changes.');
    expect(text()).not.toContain('Sources below');
    expect(fixture.nativeElement.querySelector('.analytics-donut, .analytics-open-changes')).toBeNull();
    expect(reviews).not.toHaveBeenCalled(); expect(specReviews).not.toHaveBeenCalled();
  });

  it('SP-RV-0012 Show open changes apart from the baseline: change requirements are never added to the totals', async () => {
    listProjects.mockResolvedValue([projects[0]]);
    specReviews.mockResolvedValue([change('specs/review', [requirement('s1', 'APPROVED', 'Ann'), requirement('s2', 'PENDING'), requirement('s3', 'PENDING')])]);
    reviews.mockResolvedValue([change('changes/c', [requirement('c1', 'APPROVED', 'Ann'), requirement('c2', 'PENDING')])]);
    await render();

    expect(cards()).toEqual(['1', '2', '0', '1', '3']);
    expect(fixture.nativeElement.querySelector('.analytics-open-changes').textContent).toMatch(/In open changes\s*2.*Without a decision\s*1/s);
  });

  it('SP-RV-0012 Aggregate mixed outcomes: status chart has equivalent text and Needs attention separates outcomes', async () => {
    listProjects.mockResolvedValue([projects[0]]);
    await render();

    expect(cards()).toEqual(['2', '2', '2', '4', '6']);
    expect(text()).toContain('67% of requirements have a decision');
    expect(fixture.nativeElement.querySelector('.analytics-donut').getAttribute('aria-label')).toBe('67% reviewed: 2 approved, 1 rejected, 1 changes requested, 2 pending');
    expect(fixture.nativeElement.querySelector('.analytics-attention').textContent).toMatch(/Rejected\s*1.*Changes requested\s*1/s);
  });

  it('SP-RV-0013 Reviewer bars carry text alternatives and a no-decisions message when nothing is decided', async () => {
    listProjects.mockResolvedValue([projects[0]]);
    await render();
    expect(fixture.nativeElement.querySelector('.analytics-bars').textContent).toContain('2 · 2 approved, 0 rejected, 0 changes requested');
    expect(text()).toContain('not a historical workload or performance score');

    specReviews.mockResolvedValue([change('specs/review', [requirement('p', 'PENDING')])]);
    choose('p1'); await settle();
    expect(fixture.nativeElement.querySelector('.analytics-bars')).toBeNull();
    expect(text()).toContain('No current decisions yet.');
  });

  it('SP-RV-0013 Credit baseline and open-change decisions: one reviewer row totals both', async () => {
    listProjects.mockResolvedValue([projects[0]]);
    specReviews.mockResolvedValue([change('specs/review', [requirement('s1', 'APPROVED', 'Ann')])]);
    reviews.mockResolvedValue([change('changes/c', [requirement('c1', 'APPROVED', 'Ann')])]);
    await render();

    expect(fixture.nativeElement.querySelector('.analytics-bars').textContent).toContain('2 · 2 approved, 0 rejected, 0 changes requested');
  });

  it('SP-RV-0014 A source read fails: totals unavailable, charts hidden, announced error names the source', async () => {
    reviews.mockImplementation(async ({ ref }) => { if (ref === 'p2') throw denied(500); return []; });
    await render();

    expect(cards()).toEqual(['—', '—', '—', '—', '—']);
    expect(fixture.nativeElement.querySelector('.analytics-donut, .analytics-bars')).toBeNull();
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('for Beta');
  });

  it('SP-RV-0014 A failed initial source lookup is unavailable, not empty', async () => {
    snapshots.mockRejectedValue(new Error('network'));
    await render();

    expect(cards()).toEqual(['—', '—', '—', '—', '—']);
    expect(text()).toContain('Review progress is unavailable');
  });

  it('SP-RV-0014 Retry succeeds: complete figures replace the unavailable state', async () => {
    listProjects.mockResolvedValue([projects[0]]);
    snapshots.mockRejectedValueOnce(new Error('network'));
    await render();
    expect(cards()[0]).toBe('—');

    ([...fixture.nativeElement.querySelectorAll('button')].find((item) => item.textContent.trim() === 'Retry') as HTMLButtonElement).click();
    await settle();

    expect(cards()).toEqual(['2', '2', '2', '4', '6']);
    expect(fixture.nativeElement.querySelector('[role="alert"]')).toBeNull();
  });

  it('SP-RV-0014 Selection changes during loading: obsolete responses never populate the view', async () => {
    const slow = deferred<ChangeReviewSummaryDto[]>();
    reviews.mockImplementation(async ({ ref }) => ref === 'p1' ? slow.promise : [change('changes/c', [requirement('b1', 'APPROVED', 'Cy')])]);
    fixture = TestBed.createComponent(AnalyticsPage);
    await vi.waitFor(() => { fixture.detectChanges(); expect(reviews).toHaveBeenCalledTimes(2); });
    expect(text()).toContain('Loading review progress'); expect(fixture.nativeElement.querySelector('.analytics-card ds-skeleton')).toBeTruthy();

    choose('p2'); await settle();
    slow.resolve([change('changes/c', [requirement('late', 'REJECTED', 'Bo')])]);
    await fixture.whenStable(); fixture.detectChanges();

    expect(cards()).toEqual(['1', '0', '0', '1', '1']);
  });

  it('SP-RV-0014 Leaving analytics during loading ignores late responses', async () => {
    const slow = deferred<ChangeReviewSummaryDto[]>();
    reviews.mockReturnValue(slow.promise);
    fixture = TestBed.createComponent(AnalyticsPage);
    await vi.waitFor(() => expect(reviews).toHaveBeenCalled());
    const page = fixture.componentInstance as unknown as { state: () => string; specs: () => unknown[] };
    fixture.destroy();
    slow.resolve([change('changes/c', [requirement('late', 'APPROVED', 'Ann')])]);
    await new Promise(resolve => setTimeout(resolve));

    expect(page.state()).toBe('loading'); expect(page.specs()).toEqual([]);
  });

  it('SP-RV-0014 Access is revoked: inaccessible content is cleared and the accessible scope reloaded', async () => {
    await render();
    listProjects.mockResolvedValue([projects[1]]);
    snapshots.mockImplementation(async ({ ref }) => { if (ref === 'p1') throw denied(404); return [snapshot(`base-${ref}`)]; });
    choose('p1');
    await vi.waitFor(() => { fixture.detectChanges(); expect(cards()).toEqual(['1', '0', '0', '1', '1']); });

    expect((fixture.nativeElement.querySelector('#analytics-scope') as HTMLSelectElement).value).toBe('');
    expect(text()).not.toContain('Alpha');
  });

  it('SP-RV-0014 Session expiry hands over to sign-in', async () => {
    snapshots.mockRejectedValue(denied(401));
    await render();

    expect(fixture.nativeElement.querySelector('ds-alert[role="alert"]').textContent).toContain('Your session has expired');
    ([...fixture.nativeElement.querySelectorAll('button')].find((item) => item.textContent.trim() === 'Sign in') as HTMLButtonElement).click();
    expect(signIn).toHaveBeenCalled();
  });

  it('SP-RV-0014 Use charts and controls accessibly: labelled keyboard select, announced loading, text-only meaning', async () => {
    const slow = deferred<ProjectDto[]>();
    listProjects.mockReturnValue(slow.promise);
    fixture = TestBed.createComponent(AnalyticsPage); fixture.detectChanges();
    expect(TestBed.inject(LoadingStatus).labels()).toContain('Loading review progress…');
    expect((fixture.nativeElement.querySelector('#analytics-scope') as HTMLSelectElement).disabled).toBe(true);

    slow.resolve(projects); await settle();
    const select = fixture.nativeElement.querySelector('select#analytics-scope') as HTMLSelectElement;
    expect(select.disabled).toBe(false);
    expect([...fixture.nativeElement.querySelectorAll('.analytics-legend li')].map((item) => item.textContent.replace(/\s+/g, ' ').trim()))
      .toEqual(['Approved 3', 'Rejected 1', 'Changes requested 1', 'Pending 2']);
    expect(fixture.nativeElement.querySelectorAll('.analytics-bar[aria-hidden="true"]').length).toBe(3);
  });
});
