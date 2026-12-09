import { ComponentFixture, TestBed } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { CommentApi, GitHubApi, OpenSpecPullRequestApi, OpenSpecApi, ProjectApi, ReviewApi, ResponseError, type ChangeRequestThreadDto, type ChangeReviewSummaryDto, type DecisionEventDto, type OpenSpecSnapshotDto, type ProjectDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { ProjectOverview } from './project-overview';

const project: ProjectDto = { internalRef: 'project-a', name: 'Team project', canManage: false, member: true };
const snapshot: OpenSpecSnapshotDto = {
  sourceCommitSha: 'commit-a', repositoryId: 42, defaultBranch: 'main', contentHash: 'hash', syncedAt: new Date('2026-10-15T12:00:00Z'), fileCount: 4,
  files: [
    { path: 'specs/account/spec.md', content: '### Requirement: Profile\n#### Scenario: Save\n<script>alert(1)</script>', archived: false, contentHash: 'a' },
    { path: 'specs/project/spec.md', content: '### Requirement: Project', archived: false, contentHash: 'b' },
    { path: 'changes/new/proposal.md', content: 'New proposal', archived: false, contentHash: 'c' },
    { path: 'archive/old/tasks.md', content: 'Old tasks', archived: true, contentHash: 'd' },
  ],
};
const baselineThread = (ref: string, status: 'OPEN' | 'ADDRESSED' | 'RESOLVED', overrides: Partial<ChangeRequestThreadDto> = {}): ChangeRequestThreadDto => ({
  ref, kind: 'CHANGE_REQUEST', path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 1, status, outdated: false, requestedBy: { subject: 'sub-a', displayName: 'Ada Lovelace' },
  requestedAt: new Date('2026-10-18T09:00:00Z'), messages: [{ kind: 'REQUEST', body: 'Name the window', author: { subject: 'sub-a', displayName: 'Ada Lovelace' }, createdAt: new Date('2026-10-18T09:00:00Z') }], ...overrides });
const changeDelta = { path: 'changes/new/specs/account/spec.md', content: '## MODIFIED Requirements\n### Requirement: Profile\nEdited profile', archived: false, contentHash: 'delta' };
const denied = (status: number) => new ResponseError(new Response(null, { status }));
function deferred<T>() {
  let resolve!: (value: T) => void;
  const promise = new Promise<T>(done => { resolve = done; });
  return { promise, resolve };
}

describe('ProjectOverview scenarios', () => {
  let fixture: ComponentFixture<ProjectOverview>;
  let getProject: ReturnType<typeof vi.spyOn>;
  let list: ReturnType<typeof vi.spyOn>;
  let get: ReturnType<typeof vi.spyOn>;
  let connection: ReturnType<typeof vi.spyOn>;
  let sync: ReturnType<typeof vi.spyOn>;
  const text = () => fixture.nativeElement.textContent as string;
  const click = (label: string) => {
    const button = [...fixture.nativeElement.querySelectorAll('button, a')] .find((item) => item.textContent.trim() === label) as HTMLButtonElement;
    expect(button, label).toBeTruthy(); button.click(); fixture.detectChanges();
  };
  async function render(ref = 'project-a') {
    fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', ref);
    await fixture.whenStable(); fixture.detectChanges();
  }
  /** Opens change "new" (with `changeDelta`), then the requirement page of {@code heading} from its requirement list (SP-RV-0043). */
  async function openChangePage(heading = 'Profile') {
    await render(); await settle(); click('new'); await settle();
    ([...fixture.nativeElement.querySelectorAll('.po-list .po-row:not(.po-overview)')].find((item) => item.textContent.includes(heading)) as HTMLButtonElement).click();
    await settle();
  }
  /** Opens the first requirement of the open archived change from its requirement list. */
  async function openArchivedRequirement() {
    (fixture.nativeElement.querySelector('.po-list .po-row:not(.po-overview)') as HTMLButtonElement).click(); await settle();
  }
  async function settle() {
    await vi.waitFor(() => { fixture.detectChanges(); expect(text()).not.toMatch(/Loading|Refreshing…/); });
  }
  beforeEach(() => {
    window.history.replaceState(null, "", "/projects/project-a");
    TestBed.configureTestingModule({ imports: [ProjectOverview], providers: [{ provide: AuthenticationService, useValue: { user: () => ({ access_token: 'token' }) } }] });
    vi.spyOn(OpenSpecPullRequestApi.prototype, 'listOpenSpecChangePullRequests').mockResolvedValue({ available: false, pullRequests: [] });
    vi.spyOn(OpenSpecPullRequestApi.prototype, 'syncOpenSpecChangePullRequests').mockResolvedValue({ available: false, pullRequests: [] });
    getProject = vi.spyOn(ProjectApi.prototype, 'getProject').mockResolvedValue(project);
    list = vi.spyOn(OpenSpecApi.prototype, 'listOpenSpecSnapshots').mockResolvedValue([snapshot]);
    get = vi.spyOn(OpenSpecApi.prototype, 'getOpenSpecSnapshot').mockResolvedValue(snapshot);
    connection = vi.spyOn(GitHubApi.prototype, 'getGitHubConnection').mockResolvedValue({ connected: true, syncStatus: 'SYNCED', owner: 'team', repository: 'repo' });
    vi.spyOn(ReviewApi.prototype, 'listChangeReviews').mockResolvedValue([]);
    vi.spyOn(ReviewApi.prototype, 'listChangeDecisionHistory').mockResolvedValue([]);
    vi.spyOn(ReviewApi.prototype, 'listBaselineReviews').mockResolvedValue([]);
    vi.spyOn(ReviewApi.prototype, 'listRequirementVersions').mockResolvedValue([]);
    vi.spyOn(ReviewApi.prototype, 'listChangeRequesters').mockResolvedValue([]);
    vi.spyOn(CommentApi.prototype, 'listChangeRequestThreads').mockResolvedValue([]);
    vi.spyOn(OpenSpecApi.prototype, 'getOpenSpecPriorSpecs').mockResolvedValue([]);
    sync = vi.spyOn(OpenSpecApi.prototype, 'syncOpenSpecSnapshot').mockResolvedValue(snapshot);
  });
  afterEach(() => { TestBed.resetTestingModule(); vi.restoreAllMocks(); });

  it('Member opens a project: shows identity, provenance, figures, and no management action', async () => {
    await render();
    expect(text()).toContain('Team project'); for (const detail of ['The saved baseline and changes for your team.', 'Repository:', 'Saved snapshot', 'PR discovery:']) { expect(text()).not.toContain(detail); } expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a');
    expect(fixture.nativeElement.querySelectorAll('.metrics strong')[0].textContent).toBe('2');
    expect(text()).not.toContain('Project settings'); expect(text()).not.toContain('project-a');
    expect(sync).not.toHaveBeenCalled();
  });

  it.each([403, 404])('Project cannot be read: uses the same unavailable state for %s', async status => {
    getProject.mockRejectedValue(denied(status)); await render();
    expect(text()).toContain('This project is unavailable.'); expect(text()).not.toContain('Team project'); expect(get).not.toHaveBeenCalled();
  });

  it('Project cannot be read after access loss: clears saved content', async () => {
    await render(); getProject.mockRejectedValue(denied(404)); sync.mockRejectedValue(denied(404)); click('Refresh'); await settle();
    expect(text()).toContain('This project is unavailable.'); expect(text()).not.toContain('commit-a');
  });

  it('Project changes during loading: clears old content and discards late responses', async () => {
    await render();
    const late = deferred<ProjectDto>(); getProject.mockReturnValueOnce(late.promise).mockResolvedValueOnce({ ...project, name: 'Project C' });
    fixture.componentRef.setInput('projectRef', 'project-b'); fixture.detectChanges();
    expect(text()).not.toContain('Team project');
    fixture.componentRef.setInput('projectRef', 'project-c'); await settle();
    late.resolve({ ...project, name: 'Late project B' }); await settle();
    expect(text()).toContain('Project C'); expect(text()).not.toContain('Late project B');
  });

  it('Project loads: shows the overview layout with placeholders', async () => {
    getProject.mockReturnValue(deferred<ProjectDto>().promise); await render();
    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('.overview-heading .ds-eyebrow')?.textContent).toBe('Project overview');
    expect(page.querySelector('h1 ds-skeleton')).toBeTruthy();
    expect(page.querySelectorAll('.metrics ds-stat')).toHaveLength(4);
    expect(page.querySelector('.overview-columns > ds-panel.baseline [aria-busy="true"]')).toBeTruthy();
    expect(page.querySelectorAll('.overview-columns > aside > ds-panel [aria-busy="true"]')).toHaveLength(2);
  });

  it('Spec link loads: shows the list and detail columns, not the overview', async () => {
    window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md');
    getProject.mockReturnValue(deferred<ProjectDto>().promise); await render();
    const page = fixture.nativeElement as HTMLElement;
    expect(page.querySelector('.po-work.po-columns > .po-list[aria-busy="true"]')).toBeTruthy();
    expect(page.querySelector('.po-work.po-columns > .po-detail[aria-busy="true"]')).toBeTruthy();
    expect(page.querySelector('.overview-heading, .metrics')).toBeNull();
  });

  it('Pull requests arrive before the snapshot: keeps the loading layout', async () => {
    vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [] });
    list.mockReturnValue(deferred<OpenSpecSnapshotDto[]>().promise); await render(); await fixture.whenStable(); fixture.detectChanges();
    expect(text()).not.toContain('No saved baseline snapshot yet'); expect(fixture.nativeElement.querySelector('.overview-columns aside .open-changes')).toBeNull();
  });

  it('loads the latest successful snapshot by its exact commit even if summaries are unordered', async () => {
    list.mockResolvedValue([{ ...snapshot, sourceCommitSha: 'older', syncedAt: new Date('2025-01-01') }, snapshot]);
    await render(); expect(get).toHaveBeenCalledWith({ ref: 'project-a', commitSha: 'commit-a' });
  });

  it('Filter baseline specs: matches path and content case-insensitively without changing totals', async () => {
    await render();
    const input = fixture.nativeElement.querySelector('input') as HTMLInputElement;
    for (const query of ['ACCOUNT', 'PROFILE']) {
      input.value = query; input.dispatchEvent(new Event('input')); fixture.detectChanges();
      expect(fixture.nativeElement.querySelectorAll('.spec-row')).toHaveLength(1);
      expect(fixture.nativeElement.querySelector('.metrics strong').textContent).toBe('2');
    }
  });

  it('No capabilities match: offers a clear filter action', async () => {
    await render(); const input = fixture.nativeElement.querySelector('input'); input.value = 'missing'; input.dispatchEvent(new Event('input')); fixture.detectChanges();
    expect(text()).toContain('No matching capabilities.'); click('Clear filter'); expect(fixture.nativeElement.querySelectorAll('.spec-row')).toHaveLength(2);
  });

  it.each([['new', 'New proposal', 'changes/new/proposal.md'], ['old', 'Old tasks', 'archive/old/tasks.md']])('Inspect an active or archived change: %s', async (name, content, path) => {
    await render();
    const button = [...fixture.nativeElement.querySelectorAll('.change-link')].find((item) => item.textContent.includes(name)) as HTMLButtonElement;
    button.click(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('pre').textContent).toBe(content); expect(text()).toContain(path); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a');
  });

  it('Read a baseline spec safely: displays inert exact text and preserves the filter on return', async () => {
    await render(); const input = fixture.nativeElement.querySelector('input'); input.value = 'profile'; input.dispatchEvent(new Event('input')); fixture.detectChanges();
    click('Accountaccount'); click('Source'); expect(fixture.nativeElement.querySelector('pre').textContent).toBe(snapshot.files[0].content);
    expect(fixture.nativeElement.querySelector('script')).toBeNull();
    fixture.nativeElement.querySelector('.nav-all').click(); fixture.detectChanges(); expect(fixture.nativeElement.querySelector('input').value).toBe('profile');
    expect(fixture.nativeElement.querySelectorAll('.spec-row')).toHaveLength(1);
  });

  it('Decide in the baseline view (SP-RV-0026): rows show version and open threads, and approving happens on the requirement page', async () => {
    const decidedAt = new Date('2026-10-19T08:00:00Z');
    const pending = { changePath: 'specs/account', name: 'account', status: 'NOT_STARTED' as const, total: 1, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 1, capabilities: ['account'] };
    vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([{ ...pending, requirements: [{ path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 10, contentHash: 'h', decision: 'PENDING' }] }]);
    vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([baselineThread('t1', 'OPEN'), baselineThread('t2', 'ADDRESSED'), baselineThread('t3', 'RESOLVED')]);
    const record = vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockResolvedValue({ ...pending, status: 'APPROVED', recorded: 1, approved: 1, pending: 0,
      requirements: [{ path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 10, contentHash: 'h', decision: 'APPROVED', decidedBy: { subject: 'sub-a', displayName: 'Ada Lovelace' }, decidedAt }] });
    await render(); click('Accountaccount'); await settle(); await settle();
    const row = () => fixture.nativeElement.querySelector('.requirement-outcome').textContent as string;
    expect(row()).toContain('v10'); expect(row()).toContain('2 open');
    expect(fixture.nativeElement.querySelector('.spec-document .requirement-body, .spec-document .history-event, .spec-document .requirement-decision-form')).toBeNull();
    expect(fixture.nativeElement.querySelector('.requirement-link').getAttribute('aria-expanded')).toBeNull();
    fixture.nativeElement.querySelector('.requirement-link').click(); await settle();
    click('Approve'); await settle();
    expect(record).toHaveBeenCalledWith(expect.objectContaining({ commitSha: 'commit-a', recordRequirementDecisionRequest: expect.objectContaining({ requirement: 'Profile', decision: 'APPROVED' }) }));
    await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.requirement-status').textContent).toContain('Approved'); });
    click('account'); await settle();
    expect(row()).toContain('by Ada Lovelace');
  });

  it('Open a requirement from the baseline view (SP-RV-0026, SP-P-0018): the row opens its page instead of expanding', async () => {
    vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([{ changePath: 'specs/account', name: 'account', status: 'NOT_STARTED', total: 1, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 1, contentHash: 'h', decision: 'PENDING' }] }]);
    await render(); click('Accountaccount'); await settle(); await settle();
    fixture.nativeElement.querySelector('.requirement-link').click(); await settle();
    expect(new URLSearchParams(location.search).get('requirement')).toBe('Profile');
    expect(fixture.nativeElement.querySelector('app-requirement-page')).not.toBeNull();
    click('Request change'); fixture.detectChanges();
    expect((fixture.nativeElement.querySelector('.requirement-workspace input[value="CHANGES_REQUESTED"]') as HTMLInputElement).checked).toBe(true);
  });

  it('Non-member views baseline decisions (SP-RV-0026): rows show outcomes and the page offers no decision controls', async () => {
    vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([{ changePath: 'specs/account', name: 'account', status: 'APPROVED', total: 1, recorded: 1, approved: 1, rejected: 0, changesRequested: 0, pending: 0,
      capabilities: ['account'], requirements: [{ path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 1, contentHash: 'h', decision: 'APPROVED', decidedBy: { subject: 'sub-a', displayName: 'Ada Lovelace' }, decidedAt: new Date('2026-10-19') }] }]);
    getProject.mockResolvedValue({ ...project, member: false });
    await render(); click('Accountaccount'); await settle(); await settle();
    expect(fixture.nativeElement.querySelector('.requirement-outcome').textContent).toContain('by Ada Lovelace');
    fixture.nativeElement.querySelector('.requirement-link').click(); await settle();
    expect(fixture.nativeElement.querySelector('.requirement-page-actions')).toBeNull();
  });

  describe('Baseline review rollup (SP-RV-0029 to SP-RV-0031)', () => {
    const ada = { subject: 'sub-a', displayName: 'Ada Lovelace' };
    const decidedAt = new Date('2026-10-18T14:32:00Z');
    function baseline(capability: string, decisions: Record<string, 'PENDING' | 'APPROVED' | 'REJECTED' | 'CHANGES_REQUESTED'>): ChangeReviewSummaryDto {
      const values = Object.values(decisions); const count = (decision: string) => values.filter(value => value === decision).length;
      return { changePath: `specs/${capability}`, name: capability, status: 'IN_REVIEW', total: values.length, recorded: values.length - count('PENDING'), approved: count('APPROVED'), rejected: count('REJECTED'),
        changesRequested: count('CHANGES_REQUESTED'), pending: count('PENDING'), capabilities: [capability],
        requirements: Object.entries(decisions).map(([requirement, decision]) => ({ path: `specs/${capability}/spec.md`, requirement, contentVersion: 1, contentHash: 'h', decision, ...(decision === 'PENDING' ? {} : { decidedBy: ada, decidedAt }) })) };
    }
    const rows = () => [...fixture.nativeElement.querySelectorAll('.spec-row')].map((row: Element) => [...row.querySelectorAll('.review-cell')].map(cell => cell.textContent!.trim()));
    const domainRow = () => [...fixture.nativeElement.querySelector('.domain-heading').querySelectorAll('.review-cell')].map((cell) => cell.textContent.trim());

    it('Show baseline progress and roll up capabilities and domains', async () => {
      vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([baseline('account', { Profile: 'APPROVED' }), baseline('project', { Project: 'CHANGES_REQUESTED' })]);
      await render(); await settle();
      expect(text()).toContain('1 of 2 requirements approved');
      expect(fixture.nativeElement.querySelector('.baseline-review [role="img"]').getAttribute('aria-label')).toBe('1 approved, 1 changes requested, 0 rejected, 0 pending');
      expect(rows()).toEqual([['Approved', '1/1 approved'], ['Changes requested', '0/1 approved']]);
      expect(domainRow()).toEqual(['Changes requested', '1/2 approved']);
    });

    it('Nothing decided yet: shows Not reviewed', async () => {
      vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([baseline('account', { Profile: 'APPROVED' }), baseline('project', { Project: 'PENDING' })]);
      await render(); await settle();
      expect(rows()[1]).toEqual(['Not reviewed', '0/1 approved']);
      expect(domainRow()).toEqual(['In review', '1/2 approved']);
    });

    it('Review data fails to load: shows Unavailable with retry and keeps the table usable', async () => {
      vi.mocked(ReviewApi.prototype.listBaselineReviews).mockRejectedValueOnce(new Error('down')).mockResolvedValue([baseline('account', { Profile: 'APPROVED' })]);
      await render(); await settle();
      expect(text()).toContain('Review progress is unavailable.'); expect(text()).not.toContain('requirements approved');
      expect(rows()).toEqual([['Unavailable', ''], ['Unavailable', '']]);
      click('Retry review progress'); await settle();
      expect(text()).toContain('1 of 1 requirements approved'); expect(rows()[1]).toEqual(['—', '']);
    });

    it('Project changes while review data loads: ignores the late result', async () => {
      const late = deferred<ChangeReviewSummaryDto[]>();
      vi.mocked(ReviewApi.prototype.listBaselineReviews).mockReturnValueOnce(late.promise).mockResolvedValue([]);
      await render(); fixture.componentRef.setInput('projectRef', 'project-b'); await settle();
      late.resolve([baseline('account', { Profile: 'APPROVED' })]); await settle();
      expect(fixture.componentInstance['baselineReviews']()).toEqual([]); expect(text()).not.toContain('requirements approved');
    });

    it('Show only blocked specs, and combine a filter with search without changing totals', async () => {
      vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([baseline('account', { Profile: 'APPROVED' }), baseline('project', { Project: 'REJECTED' })]);
      await render(); await settle();
      click('Blocked · 1');
      expect(rows()).toEqual([['Rejected', '0/1 approved']]); expect(text()).toContain('Showing 1 of 2 capabilities');
      expect(domainRow()).toEqual(['Rejected', '1/2 approved']);
      click('Approved · 1'); const input = fixture.nativeElement.querySelector('#baseline-filter'); input.value = 'project'; input.dispatchEvent(new Event('input')); fixture.detectChanges();
      expect(rows()).toEqual([]); expect(text()).toContain('1 of 2 requirements approved');
      input.value = 'profile'; input.dispatchEvent(new Event('input')); fixture.detectChanges();
      expect(rows()).toEqual([['Approved', '1/1 approved']]);
    });

    describe('Baseline spec view', () => {
      beforeEach(() => {
        const files = [{ ...snapshot.files[0], content: '### Requirement: Profile\n#### Scenario: Save\n\n### Requirement: Email\n#### Scenario: Change' }, ...snapshot.files.slice(1)];
        get.mockResolvedValue({ ...snapshot, files }); list.mockResolvedValue([{ ...snapshot, files }]);
        vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([baseline('account', { Profile: 'APPROVED', Email: 'PENDING' })]);
        vi.mocked(ReviewApi.prototype.listChangeDecisionHistory).mockResolvedValue([
          { path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 1, decision: 'APPROVED', decidedBy: ada, decidedAt, current: true },
          { path: 'specs/account/spec.md', requirement: 'Email', contentVersion: 1, decision: 'APPROVED', decidedBy: ada, decidedAt: new Date('2026-09-02'), current: false },
        ]);
      });
      const outcomes = () => [...fixture.nativeElement.querySelectorAll('.requirement-outcome')].map((item) => item.textContent.replace(/\s+/g, ' ').trim());

      it('Read outcomes without expanding, including a requirement changed after its decision', async () => {
        await render(); click('Accountaccount'); await settle(); await settle();
        expect(fixture.nativeElement.querySelector('.po-list-progress').textContent).toContain('1 of 2 approved');
        expect(outcomes()[0]).toMatch(/^Approved ?by Ada Lovelace · /); expect(outcomes()[1]).toMatch(/^Needs a decision ?Decided on earlier text ?v1$/);
        expect(fixture.nativeElement.querySelector('.spec-purpose aside')).toBeNull();
        expect(fixture.nativeElement.querySelector('.spec-introduction')).not.toBeNull();
      });

      it('See a carried-forward decision (SP-RV-0033): labels it on the requirement page', async () => {
        const imported = { importSource: 'openspec-review-artifact', externalDecidedAt: new Date('2026-09-02'), carriedForward: true };
        const review = baseline('account', { Profile: 'APPROVED', Email: 'PENDING' });
        vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([{ ...review, requirements: [{ ...review.requirements[0], ...imported }, review.requirements[1]] }]);
        vi.mocked(ReviewApi.prototype.listChangeDecisionHistory).mockResolvedValue([{ path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 1, decision: 'APPROVED', decidedBy: ada, decidedAt, current: true, ...imported }]);
        await render(); click('Accountaccount'); await settle(); await settle();
        fixture.nativeElement.querySelector('.requirement-link').click(); await settle();
        expect(fixture.nativeElement.querySelector('.version-event').textContent).toMatch(/Ada Lovelace approved.*imported from openspec-review-artifact.*carried forward from earlier text/s);
      });

      it('Filter requirements keeps the review status and counts', async () => {
        await render(); click('Accountaccount'); await settle(); await settle();
        fixture.nativeElement.querySelector('[aria-label="Needs a decision, 1"]').click(); fixture.detectChanges();
        expect(fixture.nativeElement.querySelectorAll('.po-row.requirement-link')).toHaveLength(1); expect(outcomes()[0]).toContain('Needs a decision');
        expect(fixture.nativeElement.querySelector('.po-list-progress').textContent).toContain('1 of 2 approved');
      });

      it('Decision updates the summary without a reload', async () => {
        vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockResolvedValue(baseline('account', { Profile: 'APPROVED', Email: 'APPROVED' }));
        await render(); click('Accountaccount'); await settle(); await settle();
        fixture.nativeElement.querySelectorAll('.requirement-link')[1].click(); await settle();
        click('Approve'); await settle();
        await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.requirement-status').textContent).toContain('Approved'); });
        click('account'); await settle();
        expect(fixture.nativeElement.querySelector('.po-list-progress').textContent).toContain('2 of 2 approved'); expect(outcomes()[1]).toMatch(/^Approved ?by Ada Lovelace/);
        fixture.nativeElement.querySelector('.nav-all').click(); await settle();
        expect(rows()[0]).toEqual(['Approved', '2/2 approved']);
      });

      describe('Spec overview tabs (SP-RV-0055)', () => {
        const tabs = () => [...fixture.nativeElement.querySelectorAll('.spec-overview-head [role="tab"]')].map((tab) => tab.textContent.replace(/\s+/g, ' ').trim());
        const tab = (label: string) => { ([...fixture.nativeElement.querySelectorAll('.spec-overview-head [role="tab"]')].find((item) => item.textContent.trim().startsWith(label)) as HTMLElement).click(); fixture.detectChanges(); };
        const cards = () => [...fixture.nativeElement.querySelectorAll('#panel-spec-discussions .thread-card')].map((card) => card.textContent.replace(/\s+/g, ' ').trim());
        const archived = { path: 'archive/2026-09-01-old/specs/account/spec.md', content: '## ADDED Requirements\n### Requirement: Email', archived: true, contentHash: 'arch' };
        const openDelta = { path: 'changes/new/specs/account/spec.md', content: '## MODIFIED Requirements\n### Requirement: Profile', archived: false, contentHash: 'delta' };

        it('Tabs mirror the requirement page', async () => {
          const files = [{ ...snapshot.files[0], content: '### Requirement: Profile\n#### Scenario: Save\n\n### Requirement: Email\n#### Scenario: Change' }, ...snapshot.files.slice(1), archived, openDelta];
          get.mockResolvedValue({ ...snapshot, files }); list.mockResolvedValue([{ ...snapshot, files }]);
          vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([baselineThread('t1', 'OPEN'), baselineThread('t2', 'ADDRESSED', { requirement: 'Email' }), baselineThread('t3', 'RESOLVED')]);
          await render(); click('Accountaccount'); await settle(); await settle();
          expect(tabs()).toEqual(['Purpose', 'Discussions 2', 'Versions 2', 'Open changes 1']);
        });

        it('Open a spec discussion', async () => {
          const files = [{ ...snapshot.files[0], content: '### Requirement: `SP-RV-0012` Profile\n#### Scenario: Save' }, ...snapshot.files.slice(1)];
          get.mockResolvedValue({ ...snapshot, files }); list.mockResolvedValue([{ ...snapshot, files }]);
          vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([baselineThread('t1', 'OPEN', { requirement: '`SP-RV-0012` Profile' })]);
          await render(); click('Accountaccount'); await settle(); await settle();
          tab('Discussions');
          expect(cards()).toHaveLength(1); expect(cards()[0]).toMatch(/^SP-RV-0012 · Change request · Ada Lovelace ?0 replies ?Open$/);
          (fixture.nativeElement.querySelector('#panel-spec-discussions .thread-card') as HTMLElement).click(); await settle();
          expect(new URLSearchParams(location.search).get('requirement')).toBe('`SP-RV-0012` Profile');
          expect(fixture.nativeElement.querySelector('app-requirement-page [role="tab"][aria-selected="true"]').textContent).toContain('Discussions');
          expect(fixture.nativeElement.querySelector('app-requirement-page .thread-card[aria-expanded="true"]')).not.toBeNull();
        });

        it('Resolved threads stay behind a toggle', async () => {
          vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([baselineThread('t1', 'OPEN'), baselineThread('t3', 'RESOLVED', { requirement: 'Email' })]);
          await render(); click('Accountaccount'); await settle(); await settle();
          tab('Discussions');
          expect(cards()).toHaveLength(1); expect(cards()[0]).toContain('Profile');
          click('› 1 resolved');
          expect(cards()).toHaveLength(2); expect(cards()[1]).toContain('Email');
        });

        it('No discussions, and a spec without archived changes is version 1', async () => {
          await render(); click('Accountaccount'); await settle(); await settle();
          expect(tabs()).toContain('Versions 1');
          tab('Discussions');
          const panel = fixture.nativeElement.querySelector('#panel-spec-discussions') as HTMLElement;
          expect(panel.textContent).toContain('No discussions.'); expect(panel.textContent).not.toContain('Start a discussion');
        });

        it('Thread loading fails: offers retry', async () => {
          vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockRejectedValueOnce(new Error('down')).mockResolvedValue([baselineThread('t1', 'OPEN')]);
          await render(); click('Accountaccount'); await settle(); await settle();
          tab('Discussions'); expect(text()).toContain('Threads are unavailable.');
          click('Retry'); await settle(); await settle();
          expect(text()).not.toContain('Threads are unavailable.'); expect(cards()).toHaveLength(1);
        });

        it('Open an archived version', async () => {
          const files = [...snapshot.files, archived];
          get.mockResolvedValue({ ...snapshot, files }); list.mockResolvedValue([{ ...snapshot, files }]);
          await render(); click('Accountaccount'); await settle(); await settle();
          tab('Versions');
          const version = fixture.nativeElement.querySelector('#panel-spec-versions button.version-entry') as HTMLElement;
          expect(version).not.toBeNull(); version.click(); await settle();
          expect(fixture.componentInstance['comparisonChange']()?.archived).toBe(true);
        });

        it('Shows an archived PR delta among the changes open for review', async () => {
          vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({
            available: true, pullRequests: [{ ...pr(42), files: [archived] }]
          });
          await render();
          const entry = fixture.componentInstance['activeChanges']().find(change => change.pr?.number === 42);
          expect(entry?.files[0].path).toBe(archived.path);
          expect(entry?.archived).toBe(false);
        });

        it('Open change shows its pull request', async () => {
          vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [{ ...pr(42), files: [...pr(42).files, openDelta] }] });
          await render(); click('Accountaccount'); await settle(); await settle();
          tab('Open changes');
          expect(fixture.nativeElement.querySelector('#panel-spec-changes .context-row').textContent).toContain('PR #42');
        });
      });
    });
  });

  describe('Requirement page (SP-RV-0037 to SP-RV-0041)', () => {
    const ada = { subject: 'sub-a', displayName: 'Ada Lovelace' };
    const page = () => fixture.nativeElement.querySelector('app-requirement-page') as HTMLElement;
    const panel = () => fixture.nativeElement.querySelector('.requirement-workspace') as HTMLElement;
    const param = (name: string) => new URLSearchParams(location.search).get(name);
    beforeEach(() => {
      const files = [{ ...snapshot.files[0], content: '### Requirement: Profile\nThe system SHALL save a profile.\n#### Scenario: Save\n\n### Requirement: Email\n#### Scenario: Change' }, ...snapshot.files.slice(1)];
      get.mockResolvedValue({ ...snapshot, files }); list.mockResolvedValue([{ ...snapshot, files }]);
      vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([{ changePath: 'specs/account', name: 'account', status: 'IN_REVIEW', total: 2, recorded: 1, approved: 1, rejected: 0, changesRequested: 0, pending: 1, capabilities: ['account'],
        requirements: [{ path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 2, contentHash: 'h2', decision: 'APPROVED', decidedBy: ada, decidedAt: new Date('2026-10-19') },
          { path: 'specs/account/spec.md', requirement: 'Email', contentVersion: 1, contentHash: 'e', decision: 'PENDING' }] }]);
      vi.mocked(ReviewApi.prototype.listChangeDecisionHistory).mockResolvedValue([
        { path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 2, decision: 'APPROVED', decidedBy: ada, decidedAt: new Date('2026-10-19'), current: true },
        { path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 1, decision: 'REJECTED', reason: 'Too vague', decidedBy: ada, decidedAt: new Date('2026-10-01'), current: false },
      ]);
      vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([baselineThread('t1', 'OPEN', { contentVersion: 2 })]);
    });

    it('Restore a bookmarked requirement with its thread, and move to the next requirement', async () => {
      window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Profile&thread=t1');
      await render(); await settle(); await settle();
      expect(page().textContent).toContain('1 of 2');
      expect(panel().querySelector('app-change-request-thread')?.textContent).toContain('Name the window');
      expect(panel().querySelector('.requirement-page-history')).not.toBeNull();
      (page().querySelector('.thread-card[aria-expanded="true"]') as HTMLButtonElement).click(); fixture.detectChanges();
      expect(param('thread')).toBeNull(); expect(panel().querySelector('.thread-card')).not.toBeNull(); expect(panel().querySelector('.requirement-page-history')).not.toBeNull();
      click('Next ›'); await settle();
      expect(param('requirement')).toBe('Email'); expect(param('thread')).toBeNull(); expect(page().textContent).toContain('2 of 2');
    });

    it('Open a mention from My reviews: restores its thread with the mentioned message marked, and drops the mark on the next selection (SP-RV-0016)', async () => {
      const reply = { kind: 'REPLY' as const, ref: 'm2', body: 'Over to @ada', author: ada, createdAt: new Date('2026-10-19T09:00:00Z'),
        mentions: [{ subject: 'sub-a', username: 'ada', displayName: 'Ada Lovelace', start: 8, end: 12 }] };
      const thread = baselineThread('t1', 'OPEN', { contentVersion: 2 });
      vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([{ ...thread, messages: [...thread.messages, reply] }]);
      window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Profile&thread=t1&message=m2');
      await render(); await settle(); await settle();
      const marked = panel().querySelector('[data-message="m2"]')!;
      expect(marked.classList).toContain('focused'); expect(marked.querySelector('strong.mention')?.textContent).toBe('@ada');
      (page().querySelector('.thread-card[aria-expanded="true"]') as HTMLButtonElement).click(); fixture.detectChanges();
      expect(param('message')).toBeNull();
    });

    it('Requirement no longer in the spec: says so and links back to the spec', async () => {
      window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Gone');
      await render(); await settle(); await settle();
      expect(page().textContent).toContain('Requirement not in this snapshot');
      click('Back to account'); await settle();
      expect(param('requirement')).toBeNull(); expect(fixture.nativeElement.querySelector('.spec-overview')).not.toBeNull();
    });

    it('See open changes only, and open a change at the requirement (SP-RV-0045)', async () => {
      const files = [{ ...snapshot.files[0], content: '### Requirement: Profile\nThe system SHALL save a profile.\n#### Scenario: Save\n\n### Requirement: Email\n#### Scenario: Change' }, ...snapshot.files.slice(1),
        { path: 'changes/new/specs/account/spec.md', content: '## MODIFIED Requirements\n### Requirement: Profile\nThe system SHALL save a profile quickly.', archived: false, contentHash: 'm' },
        { path: 'changes/archive/2026-09-01-add-profile/specs/account/spec.md', content: '## ADDED Requirements\n### Requirement: Email\n\n### Requirement: Profile\nThe system SHALL save a profile.', archived: true, contentHash: 'n' }];
      get.mockResolvedValue({ ...snapshot, files }); list.mockResolvedValue([{ ...snapshot, files }]);
      window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Profile');
      await render(); await settle(); await settle();
      const changes = () => [...panel().querySelectorAll('.change-row')].map((item) => item.textContent.replace(/\s+/g, ' ').trim());
      expect(changes()).toEqual([expect.stringMatching(/^new ?Modified/)]);
      (panel().querySelectorAll('.change-row')[0] as HTMLButtonElement).click(); await settle();
      expect(fixture.nativeElement.querySelector('app-change-comparison')).not.toBeNull();
      expect(fixture.nativeElement.querySelector('app-requirement-page')).not.toBeNull(); expect(param('requirement')).toBe('Profile');
    });

    it('Open an archived change from a requirement (SP-RV-0043): read-only requirement page with the same panels, restored from its URL', async () => {
      const files = [{ ...snapshot.files[0], content: '### Requirement: Profile\nThe system SHALL save a profile.\n#### Scenario: Save' }, ...snapshot.files.slice(1),
        { path: 'changes/archive/2026-09-01-add-profile/specs/account/spec.md', content: '## ADDED Requirements\n### Requirement: Profile\nThe system SHALL save a profile.', archived: true, contentHash: 'n' }];
      get.mockResolvedValue({ ...snapshot, files }); list.mockResolvedValue([{ ...snapshot, files }]);
      window.history.replaceState(null, '', '/projects/project-a?spec=changes%2Farchive%2F2026-09-01-add-profile%2Fspecs%2Faccount%2Fspec.md&requirement=Profile');
      await render(); await settle(); await settle();
      expect(fixture.nativeElement.querySelector('app-requirement-page app-change-comparison')).not.toBeNull();
      expect(panel().querySelector('.requirement-page-changes')).not.toBeNull(); expect(panel().querySelector('.requirement-page-history')).not.toBeNull();
      expect(text()).not.toContain('Request change');
      expect(vi.mocked(ReviewApi.prototype.listRequirementVersions)).toHaveBeenLastCalledWith(expect.objectContaining({ path: 'specs/account/spec.md', requirement: 'Profile' }));
    });

    it('Read an earlier decision: selects its version and labels it superseded', async () => {
      window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Profile');
      await render(); await settle(); await settle();
      const versions = () => [...page().querySelectorAll('.version-entry')].map((item) => item.textContent.replace(/\s+/g, ' ').trim());
      expect(page().querySelector('.requirement-page-history .current-version')!.textContent).toContain('Current baseline'); expect(versions()).toHaveLength(2); expect(versions().join(' ')).not.toMatch(/Text v\d/);
      (page().querySelectorAll('.version-row')[1] as HTMLButtonElement).click(); fixture.detectChanges();
      const rejected = [...page().querySelectorAll('.version-event')].find((item) => item.textContent.includes('rejected')) as HTMLButtonElement;
      expect(rejected.textContent).toContain('Superseded');
      rejected.click(); fixture.detectChanges();
      expect(param('version')).toBe('1'); expect(panel().textContent).toContain('Decisions on earlier text'); expect(panel().textContent).toContain('Too vague');
    });

    it('Request a change on selected text: quotes it, records it and shows the new thread in the panel', async () => {
      const created = baselineThread('t9', 'OPEN', { contentVersion: 2, requestedBy: { subject: '', displayName: 'You' }, requestedAt: new Date('2026-10-20T10:00:00Z'), quote: 'The system SHALL save a profile.' });
      const record = vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockResolvedValue({ changePath: 'specs/account', name: 'account', status: 'IN_REVIEW', total: 2, recorded: 1, approved: 0, rejected: 0, changesRequested: 1, pending: 1, capabilities: ['account'],
        requirements: [{ path: 'specs/account/spec.md', requirement: 'Profile', contentVersion: 2, contentHash: 'h2', decision: 'CHANGES_REQUESTED', decidedBy: ada, decidedAt: new Date('2026-10-20T10:00:00Z') },
          { path: 'specs/account/spec.md', requirement: 'Email', contentVersion: 1, contentHash: 'e', decision: 'PENDING' }] });
      window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Profile');
      await render(); await settle(); await settle();
      const text = page().querySelector('.requirement-page-text .markdown-block') as HTMLElement;
      const range = document.createRange(); range.selectNodeContents(text); window.getSelection()!.removeAllRanges(); window.getSelection()!.addRange(range);
      text.dispatchEvent(new MouseEvent('mouseup', { bubbles: true })); fixture.detectChanges();
      expect(panel().textContent).toContain('The system SHALL save a profile.');
      vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([created, baselineThread('t1', 'OPEN', { contentVersion: 2 })]);
      const rationale = panel().querySelector('textarea') as HTMLTextAreaElement; rationale.value = 'Say which fields'; rationale.dispatchEvent(new Event('input')); fixture.detectChanges();
      click('Record decision'); await settle();
      await vi.waitFor(() => { fixture.detectChanges(); expect(param('thread')).toBe('t9'); });
      expect(record).toHaveBeenCalledWith(expect.objectContaining({ recordRequirementDecisionRequest: expect.objectContaining({ decision: 'CHANGES_REQUESTED', reason: 'Say which fields', quote: 'The system SHALL save a profile.' }) }));
      expect(panel().querySelector('app-change-request-thread')).not.toBeNull();
    });

    it('Open a mention from My reviews: returning to the project opens the linked requirement (SP-RV-0016)', async () => {
      window.history.replaceState(null, '', '/projects/project-a');
      await render(); await settle();
      expect(page()).toBeNull();
      fixture.componentRef.setInput('away', true); fixture.detectChanges();
      window.history.pushState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Profile');
      fixture.componentRef.setInput('away', false); await settle(); await settle();
      expect(page()).not.toBeNull(); expect(param('requirement')).toBe('Profile');
    });

    it('Start a discussion from the side panel', async () => {
      const created = baselineThread('t5', 'OPEN', { kind: 'DISCUSSION', contentVersion: 2 });
      const start = vi.spyOn(CommentApi.prototype, 'startDiscussionThread').mockResolvedValue(created);
      window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Profile');
      await render(); await settle(); await settle();
      click('Start a discussion');
      const body = panel().querySelector('#requirement-discussion') as HTMLTextAreaElement; body.value = 'Which profile fields?'; body.dispatchEvent(new Event('input')); fixture.detectChanges();
      click('Start discussion'); await settle();
      await vi.waitFor(() => { fixture.detectChanges(); expect(param('thread')).toBe('t5'); });
      (page().querySelector('.thread-card[aria-expanded="true"]') as HTMLButtonElement).click(); fixture.detectChanges();
      expect(page().querySelectorAll('.thread-card')).toHaveLength(2);
      expect(start).toHaveBeenCalledWith(expect.objectContaining({ startDiscussionThreadRequest: { path: 'specs/account/spec.md', requirement: 'Profile', body: 'Which profile fields?' } }));
    });

    it('Start a discussion on a baseline requirement: a failed save is shown on the page (SP-C-0011)', async () => {
      vi.spyOn(CommentApi.prototype, 'startDiscussionThread').mockRejectedValue(new Error('down'));
      window.history.replaceState(null, '', '/projects/project-a?spec=specs%2Faccount%2Fspec.md&requirement=Profile');
      await render(); await settle(); await settle();
      click('Start a discussion');
      const body = panel().querySelector('#requirement-discussion') as HTMLTextAreaElement; body.value = 'Which profile fields?'; body.dispatchEvent(new Event('input')); fixture.detectChanges();
      click('Start discussion'); await settle();
      await vi.waitFor(() => { fixture.detectChanges(); expect(page().textContent).toContain('The discussion could not be started. Try again.'); });
    });
  });

  it('Member refreshes a connected project: prevents duplicates and replaces figures and files together', async () => {
    await render(); const pending = deferred<typeof snapshot>(); sync.mockReturnValue(pending.promise);
    click('Refresh'); expect(text()).toContain('Refreshing…');
    const button = [...fixture.nativeElement.querySelectorAll('button, a')].find((b) => b.textContent.includes('Refreshing')) as HTMLButtonElement; button.click();
    expect(sync).toHaveBeenCalledTimes(1); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a');
    const updated = { ...snapshot, sourceCommitSha: 'commit-b', files: [] }; get.mockResolvedValue(updated); pending.resolve(updated); await settle();
    expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-b'); expect(text()).not.toContain('commit-a'); expect(fixture.nativeElement.querySelector('.metrics strong').textContent).toBe('0');
  });

  it('refreshing the unchanged commit keeps the same snapshot figures', async () => {
    await render(); click('Refresh'); await settle(); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a'); expect(fixture.nativeElement.querySelector('.metrics strong').textContent).toBe('2');
  });

  it('Refresh fails: retains the last snapshot and allows retry', async () => {
    await render(); sync.mockRejectedValueOnce(new Error('network')); click('Refresh'); await settle();
    expect(text()).toContain('Couldn’t refresh changes. Showing saved data.'); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a'); expect(fixture.nativeElement.querySelector('.metrics strong').textContent).toBe('2');
    click('Refresh'); await settle(); expect(sync).toHaveBeenCalledTimes(2); expect(text()).not.toContain('Refresh failed.');
  });

  it('Manager opens settings: emits the project to the existing form', async () => {
    getProject.mockResolvedValue({ ...project, canManage: true }); await render();
    const settings = vi.fn(); fixture.componentInstance.settings.subscribe(settings); click('Project settings'); expect(settings).toHaveBeenCalledWith({ ...project, canManage: true });
  });

  it.each([true, false])('No snapshot exists: offers permission-aware guidance when connected=%s', async connected => {
    list.mockResolvedValue([]); connection.mockResolvedValue({ connected }); getProject.mockResolvedValue({ ...project, canManage: true }); await render();
    expect(text()).toContain('No saved snapshot yet'); expect(fixture.nativeElement.querySelector('.metrics')).toBeNull();
    expect(text()).toContain(connected ? 'Refresh' : 'Connect repository');
  });

  it('No snapshot exists for an ordinary disconnected member: hides connection settings', async () => {
    list.mockResolvedValue([]); connection.mockResolvedValue({ connected: false }); await render(); expect(text()).not.toContain('Connect repository');
  });

  it('Repository is disconnected: retains readable content and provenance without Refresh', async () => {
    connection.mockResolvedValue({ connected: false }); await render(); expect(fixture.componentInstance['connection']()?.connected).toBe(false); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a'); expect(text()).not.toContain('Refresh'); click('Accountaccount'); click('Source'); expect(text()).toContain('Requirement: Profile');
  });

  it('Snapshot read fails: shows an accessible retry state without claiming absence', async () => {
    list.mockRejectedValueOnce(new Error('network')); await render(); expect(text()).toContain('Saved snapshot could not be loaded.'); expect(text()).not.toContain('No saved snapshot yet');
    click('Retry snapshot'); await settle(); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a');
  });

  it('connection read failure does not hide the saved snapshot or imply disconnection', async () => {
    connection.mockRejectedValue(new Error('network')); await render(); expect(fixture.componentInstance['connectionState']()).toBe('error'); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a'); expect(text()).not.toContain('No repository connected.');
  });

  it('A content category is absent: shows zeroes and empty category messages', async () => {
    get.mockResolvedValue({ ...snapshot, files: [] }); await render(); expect(text()).toContain('No baseline specs'); expect(text()).toContain('No active changes.'); expect(text()).toContain('No archived changes.');
  });
  it('does not allow refresh to race the initial snapshot read', async () => {
    const pending = deferred<typeof snapshot[]>(); list.mockReturnValueOnce(pending.promise);
    fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', 'project-a');
    await vi.waitFor(() => { fixture.detectChanges(); expect(text()).toContain('Refresh'); });
    const refresh = [...fixture.nativeElement.querySelectorAll('button, a')].find((b) => b.textContent.trim() === 'Refresh') as HTMLButtonElement;
    expect(refresh.disabled).toBe(true); refresh.click(); expect(sync).not.toHaveBeenCalled();
    pending.resolve([snapshot]); await settle(); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a'); expect(refresh.disabled).toBe(false);
  });

  it('Project changes during loading: ignores a late snapshot response for the previous project', async () => {
    const late = deferred<OpenSpecSnapshotDto>(); get.mockReturnValueOnce(late.promise).mockResolvedValueOnce({ ...snapshot, sourceCommitSha: 'project-b-commit' });
    fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', 'project-a');
    await vi.waitFor(() => expect(get).toHaveBeenCalledOnce());
    fixture.componentRef.setInput('projectRef', 'project-b'); await settle();
    late.resolve(snapshot); await settle(); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('project-b-commit'); expect(text()).not.toContain('commit-a');
  });

  it('Snapshot read fails after a successful refresh: retains the last fully loaded snapshot', async () => {
    await render(); get.mockRejectedValueOnce(new Error('read failed')); click('Refresh'); await settle();
    expect(text()).toContain('Couldn’t refresh changes. Showing saved data.'); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a'); expect(fixture.nativeElement.querySelector('.metrics strong').textContent).toBe('2');
  });

  it('uses labeled native controls and exposes every change and saved file', async () => {
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files,
      ...Array.from({ length: 25 }, (_, index) => ({ path: `changes/change-${index}/proposal.md`, content: 'Proposal', archived: false, contentHash: `${index}` })),
      { path: 'changes/new/tasks.md', content: 'Tasks', archived: false, contentHash: 'tasks' },
    ] });
    await render(); fixture.componentInstance.sectionChange.subscribe(section => fixture.componentRef.setInput('section', section));
    expect(fixture.nativeElement.querySelector('label[for="baseline-filter"]')).toBeTruthy();
    expect(fixture.nativeElement.querySelectorAll('.open-change')).toHaveLength(10); click('All changes →'); await settle(); expect(fixture.nativeElement.querySelectorAll('.change-link')).toHaveLength(26);
    const newChange = [...fixture.nativeElement.querySelectorAll('.change-link')].find((b) => b.textContent.includes('new')) as HTMLButtonElement;
    newChange.click(); fixture.detectChanges(); click('changes/new/tasks.md'); expect(fixture.nativeElement.querySelector('pre').textContent).toBe('Tasks');
    expect(fixture.nativeElement.querySelector('pre').getAttribute('tabindex')).toBe('0');
  });

  it('Repository is disconnected during refresh: keeps saved content when project access still exists', async () => {
    await render(); sync.mockRejectedValueOnce(denied(404)); connection.mockResolvedValue({ connected: false });
    click('Refresh'); await settle(); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a'); expect(fixture.componentInstance['connection']()?.connected).toBe(false); expect(text()).not.toContain('Project unavailable');
  });

  it('Browse grouped baseline: shows readable names, paths, domain totals and summary', async () => {
    get.mockResolvedValue({ ...snapshot, files: [
      { ...snapshot.files[0], path: 'specs/adm/medical-product/spec.md', content: `---\ndomain: System Admin\n---\n${snapshot.files[0].content}` },
      { ...snapshot.files[1], path: 'specs/bil/invoice/spec.md', content: `---\ndomain: Billing\n---\n${snapshot.files[1].content}` },
    ] });
    await render(); expect(text()).toContain('System Admin'); expect(text()).toContain('Billing');
    expect(text()).toContain('Medical Product'); expect(text()).toContain('adm/medical-product'); expect(text()).not.toContain('Baseline at a glance');
    expect(fixture.nativeElement.querySelectorAll('.metrics ds-stat')).toHaveLength(4);
    expect(fixture.nativeElement.querySelectorAll('.domain-toggle[aria-expanded="true"]')).toHaveLength(2);
  });

  it('Collapse and expand domains: updates announced expansion state and hides rows', async () => {
    await render();
    const toggle = fixture.nativeElement.querySelector('.domain-toggle') as HTMLButtonElement;
    toggle.click(); fixture.detectChanges(); expect(toggle.getAttribute('aria-expanded')).toBe('false');
    const body = fixture.nativeElement.querySelector('#domain-general') as HTMLElement; expect(body.hidden).toBe(true);
    click('Expand all'); expect(body.hidden).toBe(false); click('Collapse all'); expect(body.hidden).toBe(true);
  });

  it('Baseline specs count open changes and archived versions per spec, matching the spec page', async () => {
    const files = [...snapshot.files,
      { path: 'changes/new/specs/account/spec.md', content: '### Requirement: Profile', archived: false, contentHash: 'e' },
      { path: 'changes/other/specs/account/spec.md', content: '### Requirement: Profile', archived: false, contentHash: 'f' },
      { path: 'archive/old/specs/project/spec.md', content: '### Requirement: Project', archived: true, contentHash: 'g' }];
    list.mockResolvedValue([{ ...snapshot, files }]); get.mockResolvedValue({ ...snapshot, files });
    await render(); await settle();
    const cells = (row: Element) => [...row.querySelectorAll('td')].map(cell => cell.textContent);
    expect([...fixture.nativeElement.querySelectorAll('thead th')].map((cell) => cell.textContent).slice(-2)).toEqual(['Open changes', 'Versions']);
    expect([...fixture.nativeElement.querySelectorAll('.spec-row')].map(row => cells(row).slice(-2))).toEqual([['2', '1'], ['0', '2']]);
    expect(cells(fixture.nativeElement.querySelector('.domain-heading')).slice(-2)).toEqual(['2', '3']);
  });

  it('Search within collapsed groups: reveals matches and preserves full group totals and collapse choice', async () => {
    await render(); click('Collapse all');
    const input = fixture.nativeElement.querySelector('input'); input.value = 'PROFILE'; input.dispatchEvent(new Event('input')); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#domain-general').hidden).toBe(false);
    expect(fixture.nativeElement.querySelectorAll('.spec-row')).toHaveLength(1);
    expect(fixture.nativeElement.querySelector('.domain-heading td:not(.review-cell)').textContent).toBe('2');
    expect(fixture.nativeElement.querySelector('.domain-toggle small').textContent).toContain('2 capabilities');
    input.value = ''; input.dispatchEvent(new Event('input')); fixture.detectChanges(); expect(fixture.nativeElement.querySelector('#domain-general').hidden).toBe(true);
  });

  it('Browse specs (workspace-navigation): the navigator groups specs by domain with counts and marks the open spec', async () => {
    get.mockResolvedValue({ ...snapshot, files: [{ ...snapshot.files[0], path: 'specs/adm/product/spec.md', content: `---\ndomain: System Admin\n---\n${snapshot.files[0].content}` }, { ...snapshot.files[1], path: 'specs/bil/invoice/spec.md', content: `---\ndomain: Billing\n---\n${snapshot.files[1].content}` }] });
    await render(); await settle();
    const groups = () => [...fixture.nativeElement.querySelectorAll('.po-nav .nav-group-toggle')].map((item) => item.textContent.replace(/\s+/g, ' ').trim());
    expect(groups()).toEqual(['›System Adminadm1', '›Billingbil1']);
    const tabs = [...fixture.nativeElement.querySelectorAll('.po-nav [role="tab"]')] as HTMLElement[];
    expect(tabs.map(tab => [tab.textContent!.replace(/\s+/g, ' ').trim(), tab.getAttribute('aria-selected')])).toEqual([['Specs 2', 'true'], ['Changes 0', 'false']]);
    expect(fixture.nativeElement.querySelector('.po-nav [role="tabpanel"]')?.getAttribute('aria-labelledby')).toBe('tab-nav-specs');
    (fixture.nativeElement.querySelectorAll('.po-nav .nav-group-toggle')[1] as HTMLButtonElement).click(); fixture.detectChanges();
    ([...fixture.nativeElement.querySelectorAll('.po-nav .nav-item')].find((item) => item.textContent.includes('Invoice')) as HTMLButtonElement).click(); await settle();
    expect(new URLSearchParams(location.search).get('spec')).toBe('specs/bil/invoice/spec.md');
    expect(fixture.nativeElement.querySelector('.po-nav .nav-item[aria-current="page"]').textContent).toContain('Invoice');
  });

  it('Choose from the navigator in another section (workspace-navigation): a spec returns to the project', async () => {
    fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', 'project-a'); fixture.componentRef.setInput('away', true);
    await fixture.whenStable(); await settle();
    const sections: string[] = []; fixture.componentInstance.sectionChange.subscribe(section => sections.push(section));
    expect(fixture.nativeElement.querySelector('.po-away')).toBeTruthy(); expect(fixture.nativeElement.querySelector('h1')).toBeNull();
    (fixture.nativeElement.querySelector('.po-nav .nav-all') as HTMLButtonElement).click(); fixture.detectChanges();
    expect(sections).toEqual(['overview']);
  });

  it('Browse changes (workspace-navigation): open changes come first, then archived changes by date with the newest date open', async () => {
    get.mockResolvedValue({ ...snapshot, files: [
      { path: 'changes/new/proposal.md', content: 'New', archived: false, contentHash: 'n' },
      { path: 'archive/2026-10-02-later/proposal.md', content: 'Later', archived: true, contentHash: 'l' },
      { path: 'archive/2026-10-01-first/proposal.md', content: 'First', archived: true, contentHash: 'f' },
    ] });
    fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', 'project-a'); fixture.componentRef.setInput('section', 'changes');
    await fixture.whenStable(); await settle();
    const nav = fixture.nativeElement.querySelector('.po-nav') as HTMLElement;
    expect([...nav.querySelectorAll('.nav-heading')].map(item => item.textContent!.replace(/\s+/g, ' ').trim())).toEqual(['Open1', 'Archived2']);
    expect(nav.querySelector('.nav-change')!.textContent).toContain('new');
    expect([...nav.querySelectorAll('.nav-group-toggle')].map(item => [item.textContent!.replace(/\s+/g, ' ').trim(), item.getAttribute('aria-expanded')])).toEqual([['⌄2026-10-021', 'true'], ['›2026-10-011', 'false']]);
    expect(nav.querySelector('.nav-group ul')!.textContent).toContain('later');
  });

  it('Search within collapsed groups: matches domain labels and omits unrelated groups', async () => {
    get.mockResolvedValue({ ...snapshot, files: [{ ...snapshot.files[0], path: 'specs/adm/product/spec.md', content: `---\ndomain: System Admin\n---\n${snapshot.files[0].content}` }, { ...snapshot.files[1], path: 'specs/bil/invoice/spec.md', content: `---\ndomain: Billing\n---\n${snapshot.files[1].content}` }] });
    await render(); const input = fixture.nativeElement.querySelector('input'); input.value = 'System Admin'; input.dispatchEvent(new Event('input')); fixture.detectChanges();
    expect(fixture.nativeElement.querySelectorAll('.domain-toggle')).toHaveLength(1); expect(fixture.nativeElement.querySelectorAll('.spec-row')).toHaveLength(1);
  });

  it('Switch to the flat view: preserves query, content, and selected mode', async () => {
    await render(); const input = fixture.nativeElement.querySelector('input'); input.value = 'profile'; input.dispatchEvent(new Event('input')); fixture.detectChanges();
    click('All specs'); expect(fixture.nativeElement.querySelector('.domain-heading')).toBeNull(); expect(fixture.nativeElement.querySelectorAll('.spec-row')).toHaveLength(1);
    expect(fixture.nativeElement.querySelector('.baseline ds-segmented [aria-pressed="true"]').textContent).toBe('All specs');
    click('Grouped'); expect(input.value).toBe('profile'); expect(fixture.nativeElement.querySelector('.domain-heading')).toBeTruthy();
  });

  it('View and update decisions: renders real progress and records a requirement outcome on its requirement page', async () => {
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta] });
    const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'IN_REVIEW', total: 2, recorded: 1, approved: 1, rejected: 0, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: changeDelta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'hash', decision: 'PENDING' }] };
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([review]);
    const save = vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockResolvedValue({ ...review, recorded: 2, pending: 0, approved: 2, status: 'APPROVED', requirements: [{ ...review.requirements[0], decision: 'APPROVED' }] });
    await render(); await settle(); expect(text()).toContain('1 / 2 decisions'); expect(text()).toContain('In review');
    const progress = fixture.nativeElement.querySelector('progress'); expect(progress.value).toBe(1); expect(progress.max).toBe(2);
    expect(progress.closest('.change-progress')?.textContent).toContain('1 / 2 decisions');
    expect(fixture.nativeElement.querySelector('.outcome-counts')).toBeNull();
    await openChangePage();
    click('Approve'); await settle();
    expect(save).toHaveBeenCalledWith({ ref: 'project-a', commitSha: 'commit-a', idempotencyKey: expect.any(String), recordRequirementDecisionRequest: { path: changeDelta.path, requirement: 'Profile', decision: 'APPROVED' } });
    await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.requirement-head').textContent).toContain('Approved'); });
    fixture.nativeElement.querySelector('.nav-all').click(); fixture.detectChanges(); expect(text()).toContain('2 / 2 decisions');
  });

  it('No decisions are saved / Mixed or complete decisions: labels each card with its derived status and progress', async () => {
    const statuses: ChangeReviewSummaryDto['status'][] = ['NOT_STARTED', 'MIXED', 'APPROVED', 'REJECTED', 'CHANGES_REQUESTED'];
    get.mockResolvedValue({ ...snapshot, files: statuses.map(status => ({ path: `changes/${status.toLowerCase()}/proposal.md`, content: 'Proposal', archived: false, contentHash: status })) });
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue(statuses.map(status => {
      const recorded = status === 'NOT_STARTED' ? 0 : 2;
      return { changePath: `changes/${status.toLowerCase()}`, name: status.toLowerCase(), status, total: 2, recorded, approved: 0, rejected: 0, changesRequested: 0, pending: 2 - recorded, capabilities: ['account'], requirements: [] };
    }));
    await render(); await settle();
    const card = (name: string) => ([...fixture.nativeElement.querySelectorAll('.open-change')] as HTMLElement[]).find(item => item.textContent!.includes(name))!.textContent!;
    expect(card('not_started')).toContain('Not started'); expect(card('not_started')).toContain('0 / 2 decisions');
    expect(card('mixed')).toContain('Mixed decisions'); expect(card('mixed')).toContain('2 / 2 decisions');
    expect(card('approved')).toContain('Approved');
    expect(card('rejected')).toContain('Rejected');
    expect(card('changes_requested')).toContain('Changes requested');
  });

  it('List every changed requirement grouped under its spec, and open one from another spec', async () => {
    const project = { ...changeDelta, path: 'changes/new/specs/project/spec.md', content: '## ADDED Requirements\n### Requirement: Rename\nRename a project', contentHash: 'p' };
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta, project] });
    await render(); await settle(); click('new'); await settle();
    const list = fixture.nativeElement.querySelector('.po-list') as HTMLElement;
    expect([...list.querySelectorAll('.po-group')].map(item => item.textContent)).toEqual(['account1 requirement', 'project1 requirement']);
    expect([...list.querySelectorAll('.po-row:not(.po-overview) .po-row-title')].map(item => item.textContent)).toEqual(['Profile', 'Rename']);
    ([...list.querySelectorAll('.po-row:not(.po-overview)')].find((item) => item.textContent.includes('Rename')) as HTMLButtonElement).click(); await settle();
    expect((fixture.componentInstance as unknown as { selectedFile(): { path: string } }).selectedFile().path).toBe(project.path);
    expect(list.querySelector('.po-row[aria-current] .po-row-title')?.textContent).toBe('Rename');
  });

  describe('Separated change requirements (SP-RV-0060, SP-RV-0043)', () => {
    const account = { ...changeDelta, content: '## MODIFIED Requirements\n### Requirement: `SP-P-0001` Profile\nEdited profile\n## ADDED Requirements\n### Requirement: `SP-P-0003` Email\nNew email' };
    const project = { ...changeDelta, path: 'changes/new/specs/project/spec.md', content: '## ADDED Requirements\n### Requirement: Rename\nRename a project', contentHash: 'p' };
    const rows = () => [...fixture.nativeElement.querySelectorAll('.po-list .po-row:not(.po-overview)')] as HTMLElement[];
    const nav = () => fixture.nativeElement.querySelector('.requirement-page-nav') as HTMLElement;

    beforeEach(() => get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, account, project] }));

    it('Rows show their ID and operation / Spec bands count their requirements', async () => {
      await render(); await settle(); click('new'); await settle();
      expect(rows().map(row => [...row.querySelectorAll('.po-row-id > *')].map(item => item.textContent).join(' '))).toEqual(['SP-P-0001 Modified', 'SP-P-0003 Added', 'Added']);
      expect(rows().map(row => [...row.classList].find(name => name.startsWith('op-')))).toEqual(['op-modified', 'op-added', 'op-added']);
      expect([...fixture.nativeElement.querySelectorAll('.po-list .po-group')].map((item) => item.textContent)).toEqual(['account2 requirements', 'project1 requirement']);
    });

    it('Position across the change / Step to the next spec', async () => {
      await openChangePage('Email');
      expect(nav().textContent).toContain('account'); expect(nav().textContent).toContain('2 of 3');
      expect([...fixture.nativeElement.querySelectorAll('.requirement-page-strip i')].map((item) => item.hasAttribute('data-current'))).toEqual([false, true, false]);
      click('Next ›'); await settle();
      expect((fixture.componentInstance as unknown as { selectedFile(): { path: string } }).selectedFile().path).toBe(project.path);
      expect(nav().textContent).toContain('project'); expect(nav().textContent).toContain('3 of 3');
      expect(fixture.nativeElement.querySelector('.po-row[aria-current] .po-row-title')?.textContent).toBe('Rename');
      click('‹ SP-P-0003'); await settle();
      expect(nav().textContent).toContain('2 of 3');
    });
  });

  describe('Change requesters (SP-RV-0052, SP-RV-0053)', () => {
    const grace = { subject: 'sub-g', displayName: 'Grace Hopper' };
    const other = { ...changeDelta, path: 'changes/other/specs/account/spec.md', contentHash: 'o' };
    const navNames = () => [...fixture.nativeElement.querySelectorAll('.nav-change .nav-name')].map((item) => item.textContent.trim());
    const choose = (id: string, value: string) => { const select = fixture.nativeElement.querySelector(`#${id}`) as HTMLSelectElement; select.value = value; select.dispatchEvent(new Event('change')); fixture.detectChanges(); };

    beforeEach(() => {
      get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta, other] });
      fixture?.destroy(); window.history.replaceState(null, '', '/projects/project-a/changes');
    });

    it('Filter changes by requester: shows who requested each change and lists only the chosen requester\'s', async () => {
      vi.mocked(ReviewApi.prototype.listChangeRequesters).mockResolvedValue([{ change: 'new', requester: grace, setBy: grace, setAt: new Date('2026-10-23') }]);
      fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', 'project-a'); fixture.componentRef.setInput('section', 'changes');
      await fixture.whenStable(); await settle();
      expect(navNames()).toEqual(['new', 'other']); expect(text()).toContain('Requested by Grace Hopper');
      expect(fixture.nativeElement.querySelector('.nav-requester ds-avatars')?.getAttribute('aria-hidden')).toBe('true');
      choose('nav-requester-filter', 'sub-g');
      expect(navNames()).toEqual(['new']); expect(fixture.nativeElement.querySelector('.nav-heading .nav-count').textContent).toBe('1');
      expect(fixture.nativeElement.querySelector('#list-requester-filter')).toBeNull();
      expect(fixture.nativeElement.querySelectorAll('.open-change')).toHaveLength(1);
      choose('nav-requester-filter', 'me');
      expect(navNames()).toEqual([]); expect(text()).toContain('No open change matches this requester.');
    });

    it('A derived requester is shown with its source: the overview names the change request and the navigator and filter use the requester', async () => {
      vi.mocked(ReviewApi.prototype.listChangeRequesters).mockResolvedValue([{ change: 'new', requester: grace, changeRequest: 'CR-0003' }]);
      fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', 'project-a'); fixture.componentRef.setInput('section', 'changes');
      await fixture.whenStable(); await settle();
      expect(navNames()).toEqual(['new', 'other']); expect(text()).toContain('Requested by Grace Hopper');
      choose('nav-requester-filter', 'sub-g');
      expect(navNames()).toEqual(['new']);
      click('new'); await settle();
      expect(fixture.nativeElement.querySelector('.po-requester').textContent).toContain('Requested by Grace Hopper');
      expect(fixture.nativeElement.querySelector('.po-requester .requester-source')?.textContent).toContain('CR-0003');
    });

    it('Pick a requester on the change overview: an administrator saves it; other members see it read-only', async () => {
      vi.mocked(ReviewApi.prototype.listChangeRequesters).mockResolvedValue([{ change: 'new', requester: grace, setBy: grace, setAt: new Date('2026-10-23') }]);
      await render(); await settle(); click('new'); await settle();
      expect(fixture.nativeElement.querySelector('#change-requester')).toBeNull();
      expect(fixture.nativeElement.querySelector('.po-requester').textContent).toContain('Requested by Grace Hopper');
      fixture.destroy(); window.history.replaceState(null, '', '/projects/project-a/changes');
      vi.mocked(ReviewApi.prototype.listChangeRequesters).mockResolvedValue([]);
      getProject.mockResolvedValue({ ...project, canManage: true });
      vi.spyOn(CommentApi.prototype, 'searchProjectMentionRecipients').mockResolvedValue({ hasMore: false, recipients: [{ ...grace, username: 'grace' }] });
      const save = vi.spyOn(ReviewApi.prototype, 'setChangeRequester').mockResolvedValue({ change: 'new', requester: grace, setBy: grace, setAt: new Date() });
      await render(); await settle(); click('new'); await settle();
      const box = fixture.nativeElement.querySelector('#change-requester') as HTMLInputElement;
      box.value = 'gr'; box.dispatchEvent(new Event('input')); await fixture.whenStable(); fixture.detectChanges();
      box.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', cancelable: true })); await fixture.whenStable(); fixture.detectChanges();
      expect(save).toHaveBeenCalledWith({ ref: 'project-a', idempotencyKey: expect.any(String), setChangeRequesterRequest: { change: 'new', requester: 'sub-g' } });
      await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.po-requester .member-picker-chosen')?.textContent).toContain('Grace Hopper'); });
      expect(fixture.nativeElement.querySelector('.po-requester .member-picker-chosen ds-avatars')).toBeTruthy();
      expect((fixture.componentInstance as unknown as { requesterOf(name: string): { requester?: { subject: string } } | undefined }).requesterOf('new')?.requester?.subject).toBe('sub-g');
    });

    it('Assign a requester to an archived change: an administrator saves it under the undated change name', async () => {
      get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, { path: 'changes/archive/2026-09-01-add-profile/specs/account/spec.md', content: '## ADDED Requirements\n### Requirement: Profile\nThe system SHALL save a profile.', archived: true, contentHash: 'n' }] });
      getProject.mockResolvedValue({ ...project, canManage: true });
      vi.spyOn(CommentApi.prototype, 'searchProjectMentionRecipients').mockResolvedValue({ hasMore: false, recipients: [{ ...grace, username: 'grace' }] });
      const save = vi.spyOn(ReviewApi.prototype, 'setChangeRequester').mockResolvedValue({ change: 'add-profile', requester: grace, setBy: grace, setAt: new Date() });
      fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', 'project-a'); fixture.componentRef.setInput('section', 'archive');
      await fixture.whenStable(); await settle(); click('add-profile'); await settle();
      const box = fixture.nativeElement.querySelector('#change-requester') as HTMLInputElement;
      expect(box).toBeTruthy();
      box.value = 'gr'; box.dispatchEvent(new Event('input')); await fixture.whenStable(); fixture.detectChanges();
      box.dispatchEvent(new KeyboardEvent('keydown', { key: 'Enter', cancelable: true })); await fixture.whenStable(); fixture.detectChanges();
      expect(save).toHaveBeenCalledWith({ ref: 'project-a', idempotencyKey: expect.any(String), setChangeRequesterRequest: { change: 'add-profile', requester: 'sub-g' } });
      await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.po-requester .member-picker-chosen')?.textContent).toContain('Grace Hopper'); });
    });

    it('Requester cannot be loaded or saved: changes still list, with Retry and an alert', async () => {
      vi.mocked(ReviewApi.prototype.listChangeRequesters).mockRejectedValueOnce(new Error('down')).mockResolvedValueOnce([]);
      fixture = TestBed.createComponent(ProjectOverview); fixture.componentRef.setInput('projectRef', 'project-a'); fixture.componentRef.setInput('section', 'changes');
      await fixture.whenStable(); await settle();
      expect(navNames()).toEqual(['new', 'other']); expect(text()).toContain('Requesters could not be loaded');
      click('Retry'); await settle();
      expect(text()).not.toContain('Requesters could not be loaded');
      (fixture.nativeElement.querySelector('.nav-change') as HTMLButtonElement).click(); await settle();
      vi.spyOn(ReviewApi.prototype, 'setChangeRequester').mockRejectedValue(new Error('down'));
      await (fixture.componentInstance as unknown as { saveRequester(name: string, person: null): Promise<void> }).saveRequester('new', null); fixture.detectChanges();
      expect(fixture.nativeElement.querySelector('.po-requester [role="alert"]')?.textContent).toBe('The requester could not be saved. Try again.');
    });
  });

  it('Unassigned administrator views decisions (SP-P-0019): shows decisions without decision controls, and no members panel', async () => {
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta] });
    const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'IN_REVIEW', total: 2, recorded: 1, approved: 1, rejected: 0, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: changeDelta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'hash', decision: 'APPROVED', decidedBy: { subject: 'sub-a', displayName: 'Ada Lovelace' }, decidedAt: new Date('2026-10-16') }] };
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([review]);
    getProject.mockResolvedValue({ ...project, canManage: true, member: false });
    await render(); await settle();
    expect(fixture.nativeElement.querySelector('app-project-members')).toBeNull();
    await openChangePage();
    expect(fixture.nativeElement.querySelector('.requirement-status').textContent).toContain('Approved');
    expect(fixture.nativeElement.querySelector('.requirement-page-actions')).toBeNull(); expect(fixture.nativeElement.querySelector('.requirement-decision-form')).toBeNull();
  });

  it('See an imported decision (SP-RV-0023): labels the source and original time on the page and in Activity', async () => {
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta] });
    const externalDecidedAt = new Date('2026-09-30T08:00:00Z');
    const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'IN_REVIEW', total: 1, recorded: 1, approved: 1, rejected: 0, changesRequested: 0, pending: 0,
      capabilities: ['account'], requirements: [{ path: changeDelta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'hash', decision: 'APPROVED',
        decidedBy: { subject: 'sub-a', displayName: 'Ada Lovelace' }, decidedAt: new Date('2026-10-19'), importSource: 'openspec-review-artifact', externalDecidedAt }] };
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([review]);
    vi.mocked(ReviewApi.prototype.listChangeDecisionHistory).mockResolvedValue([{ path: changeDelta.path, requirement: 'Profile', contentVersion: 1, decision: 'APPROVED',
      decidedBy: { subject: 'sub-a', displayName: 'Ada Lovelace' }, decidedAt: new Date('2026-10-19'), current: true, importSource: 'openspec-review-artifact', externalDecidedAt }]);
    await openChangePage();
    expect(fixture.nativeElement.querySelector('.version-event').textContent).toMatch(/Ada Lovelace approved.*imported from openspec-review-artifact/s);
    expect(fixture.nativeElement.querySelector('.version-event .imported time').getAttribute('datetime')).toBe(externalDecidedAt.toISOString());
  });

  describe('decision attribution, reasons and activity (SP-RV-0009, SP-RV-0010)', () => {
    const decidedAt = new Date('2026-10-16T10:00:00Z');
    const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'IN_REVIEW', total: 2, recorded: 1, approved: 0, rejected: 1, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: 'changes/new/specs/account/spec.md', requirement: 'Profile', contentVersion: 2, contentHash: 'hash', decision: 'REJECTED', reason: 'Too <i>vague</i>', decidedBy: { subject: 'sub-a', displayName: 'Ada <b>Lovelace</b>' }, decidedAt }] };
    const events: DecisionEventDto[] = [
      { path: review.requirements[0].path, requirement: 'Profile', contentVersion: 2, decision: 'REJECTED', reason: 'Too <i>vague</i>', previousDecision: 'APPROVED', decidedBy: { subject: 'sub-a', displayName: 'Ada <b>Lovelace</b>' }, decidedAt, current: true },
      { path: review.requirements[0].path, requirement: 'Profile', contentVersion: 1, decision: 'APPROVED', decidedBy: { subject: 'sub-b', displayName: 'Grace' }, decidedAt: new Date('2026-10-15T10:00:00Z'), current: false },
      { path: review.requirements[0].path, requirement: 'Other', contentVersion: 1, decision: 'APPROVED', decidedBy: { subject: 'sub-b', displayName: 'Grace' }, decidedAt, current: true },
    ];
    let history: ReturnType<typeof vi.spyOn>;
    const activity = () => fixture.nativeElement.querySelector('.requirement-page-history') as HTMLElement;
    const items = () => [...fixture.nativeElement.querySelectorAll('.requirement-page-history .version-event')] as HTMLElement[];
    const typeReason = (value: string) => {
      const field = fixture.nativeElement.querySelector('.requirement-decision-form textarea') as HTMLTextAreaElement;
      field.value = value; field.dispatchEvent(new Event('input')); fixture.detectChanges();
    };
    const submit = () => fixture.nativeElement.querySelector('.requirement-decision-form button[type="submit"]') as HTMLButtonElement;
    beforeEach(() => {
      get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta] });
      vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([review]);
      history = vi.mocked(ReviewApi.prototype.listChangeDecisionHistory).mockResolvedValue(events);
    });

    it('See who decided a requirement: shows outcome, member, time and reason as text', async () => {
      await openChangePage();
      const head = fixture.nativeElement.querySelector('.requirement-head') as HTMLElement;
      expect(head.querySelector('.requirement-status')!.textContent).toContain('Rejected'); expect(head.textContent).not.toContain('by Ada');
      expect(head.querySelector('.requirement-page-reason')).toBeNull();
      items()[0].click(); await settle();
      const decision = fixture.nativeElement.querySelector('.version-decisions') as HTMLElement;
      expect(decision.textContent).toContain('Rejected by Ada <b>Lovelace</b>'); expect(decision.querySelector('b')).toBeNull();
      expect(decision.querySelector('time')?.getAttribute('datetime')).toBe('2026-10-16T10:00:00.000Z');
      expect(decision.querySelector('.requirement-page-reason')?.textContent).toBe('Too <i>vague</i>');
    });

    it("See a requirement's activity: loads on open and lists events newest first by version, earlier ones superseded", async () => {
      await openChangePage();
      expect(history).toHaveBeenCalledWith({ ref: 'project-a', commitSha: 'commit-a', changePath: 'changes/new', pullRequest: undefined, sourceRepository: undefined });
      expect(activity().querySelector('h2')?.textContent).toBe('Versions');
      expect(items()).toHaveLength(1);
      expect(items()[0].textContent).toContain('Ada <b>Lovelace</b>'); expect(items()[0].textContent).toContain('rejected'); expect(items()[0].querySelector('b')).toBeNull();
      expect(items()[0].textContent).toContain('was Approved'); expect(items()[0].textContent).not.toContain('Superseded');
      (fixture.nativeElement.querySelectorAll('.version-row')[1] as HTMLButtonElement).click(); fixture.detectChanges();
      expect(items()[1].textContent).toContain('Grace'); expect(items()[1].textContent).toContain('Superseded');
    });

    it('Discuss a change request: loads the change\'s threads on open and replaces a thread after a reply (SP-C-0007)', async () => {
      const author = { subject: 'sub-a', displayName: 'Ada' };
      const open: ChangeRequestThreadDto = { ref: 't1', kind: 'CHANGE_REQUEST', path: review.requirements[0].path, requirement: 'Profile', contentVersion: 1, status: 'OPEN', outdated: false, requestedBy: author, requestedAt: decidedAt,
        messages: [{ kind: 'REQUEST', body: 'Too vague', author, createdAt: decidedAt }] };
      const replied = { ...open, messages: [...open.messages, { kind: 'REPLY' as const, body: 'Fixed', author, createdAt: decidedAt }] };
      const threads = vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([open]);
      const reply = vi.spyOn(CommentApi.prototype, 'replyToChangeRequestThread').mockResolvedValue(replied);
      await render(); await settle(); click('new'); await settle();
      expect(threads).toHaveBeenCalledWith({ ref: 'project-a', commitSha: 'commit-a', changePath: 'changes/new', pullRequest: undefined, sourceRepository: undefined });
      const view = fixture.componentInstance as unknown as { threads: () => readonly ChangeRequestThreadDto[] | null; replyToThread: (thread: ChangeRequestThreadDto, body: string) => Promise<void> };
      await view.replyToThread(open, 'Fixed');
      expect(reply).toHaveBeenCalledWith(expect.objectContaining({ ref: 'project-a', commitSha: 'commit-a', thread: 't1', replyToChangeRequestThreadRequest: { body: 'Fixed' } }));
      expect(view.threads()).toEqual([replied]);
    });

    it('Ask a question about a requirement: starts a discussion and shows it first (SP-C-0012)', async () => {
      const author = { subject: 'sub-a', displayName: 'Ada' };
      const created: ChangeRequestThreadDto = { ref: 'd1', kind: 'DISCUSSION', path: review.requirements[0].path, requirement: 'Profile', contentVersion: 1, status: 'OPEN', outdated: false, requestedBy: author, requestedAt: decidedAt,
        messages: [{ kind: 'REQUEST', body: 'Refunds?', author, createdAt: decidedAt }] };
      const start = vi.spyOn(CommentApi.prototype, 'startDiscussionThread').mockResolvedValue(created);
      await render(); await settle(); click('new'); await settle();
      const view = fixture.componentInstance as unknown as { threads: () => readonly ChangeRequestThreadDto[] | null; startDiscussion: (requirement: typeof review.requirements[0], body: string) => Promise<void> };
      await view.startDiscussion(review.requirements[0], 'Refunds?');
      expect(start).toHaveBeenCalledWith(expect.objectContaining({ ref: 'project-a', commitSha: 'commit-a', startDiscussionThreadRequest: { path: review.requirements[0].path, requirement: 'Profile', body: 'Refunds?' } }));
      expect(view.threads()?.[0]).toEqual(created);
    });

    it('No decisions recorded: the Versions section lists no decisions', async () => {
      history.mockResolvedValue([]);
      await openChangePage();
      expect(items()).toHaveLength(0); expect(activity().textContent).not.toMatch(/\d+ decisions?/);
    });

    it('Enter a reason: Request change requires a non-blank rationale and submits it trimmed, then the event is prepended', async () => {
      history.mockResolvedValue([]);
      const savedAt = new Date('2026-10-16T11:00:00Z');
      const save = vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockResolvedValue({ ...review, status: 'IN_REVIEW', requirements: [{ ...review.requirements[0], decision: 'CHANGES_REQUESTED', reason: 'Add a metric', decidedBy: { subject: 'sub-c', displayName: 'Me' }, decidedAt: savedAt }] });
      await openChangePage(); click('Request change');
      expect(fixture.nativeElement.querySelector('.requirement-decision-form legend').textContent).toBe('Decision');
      const label = fixture.nativeElement.querySelector('.requirement-decision-rationale') as HTMLLabelElement;
      const field = fixture.nativeElement.querySelector('.requirement-decision-form textarea') as HTMLTextAreaElement;
      expect(label.textContent).toContain('Rationale (required)'); expect(label.htmlFor).toBe(field.id); expect(field.required).toBe(true);
      expect(submit().disabled).toBe(true); typeReason('   '); expect(submit().disabled).toBe(true); expect(save).not.toHaveBeenCalled();
      typeReason('  Add a metric '); expect(text()).toContain('15/2000'); submit().click(); fixture.detectChanges();
      expect(save).toHaveBeenCalledWith(expect.objectContaining({ recordRequirementDecisionRequest: { path: review.requirements[0].path, requirement: 'Profile', decision: 'CHANGES_REQUESTED', reason: 'Add a metric' } }));
      await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.requirement-status').textContent).toContain('Changes requested'); });
      if (!fixture.nativeElement.querySelector('.requirement-page-history')) click('← Back');
      expect(items()).toHaveLength(1); expect(items()[0].textContent).toContain('Me'); expect(history).toHaveBeenCalledTimes(1);
    });

    it('Activity cannot be loaded: shows decisions unavailable with retry and keeps the attributed outcome', async () => {
      history.mockRejectedValueOnce(new Error('offline'));
      await render(); await settle(); click('new'); await settle();
      ([...fixture.nativeElement.querySelectorAll('.po-list .po-row:not(.po-overview)')].find((item) => item.textContent.includes('Profile')) as HTMLButtonElement).click();
      await vi.waitFor(() => { fixture.detectChanges(); expect(text()).toContain('Decisions are unavailable.'); });
      expect(fixture.nativeElement.querySelector('.requirement-status').textContent).toContain('Rejected');
      click('Retry decisions'); await settle(); expect(history).toHaveBeenCalledTimes(2); expect(items()).toHaveLength(1);
    });

    it('Scope changes while activity loads: ignores the late result', async () => {
      const late = deferred<DecisionEventDto[]>(); history.mockReturnValueOnce(late.promise);
      await render(); await settle(); click('new'); fixture.nativeElement.querySelector('.nav-all').click(); fixture.detectChanges();
      late.resolve(events); await fixture.whenStable(); fixture.detectChanges();
      expect(fixture.componentInstance['history']()).toBeNull();
    });
  });

  it('Review request fails: shows unavailable and retries without fabricating counts', async () => {
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockRejectedValueOnce(new Error('offline'));
    await render(); await settle(); expect(text()).toContain('Review information is unavailable.');
    expect(fixture.nativeElement.querySelector('progress')).toBeNull(); click('Retry reviews'); await settle();
    expect(ReviewApi.prototype.listChangeReviews).toHaveBeenCalledTimes(2);
  });

  it('Review request fails while saving: retains the saved decision and allows retry', async () => {
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta] });
    const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'NOT_STARTED', total: 1, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: changeDelta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'hash', decision: 'PENDING' }] };
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([review]);
    vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockRejectedValue(new Error('offline'));
    await openChangePage(); click('Approve');
    await vi.waitFor(() => { fixture.detectChanges(); expect(text()).toContain('The decision could not be saved.'); });
    expect(fixture.nativeElement.querySelector('.requirement-head').textContent).toContain('Needs a decision');
    expect(([...fixture.nativeElement.querySelectorAll('.requirement-page-actions button')] as HTMLButtonElement[]).find(item => item.textContent!.trim() === 'Approve')!.disabled).toBe(false);
    fixture.nativeElement.querySelector('.nav-all').click(); fixture.detectChanges(); expect(text()).toContain('0 / 1 decisions');
  });

  it('Decision rejected by server: shows the listed server errors', async () => {
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta] });
    const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'NOT_STARTED', total: 1, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: changeDelta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'hash', decision: 'PENDING' }] };
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([review]);
    vi.spyOn(console, 'error').mockImplementation(() => undefined);
    vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockRejectedValue(new ResponseError(
      new Response(JSON.stringify({ detail: 'The request contains invalid values', errors: ['The quote does not appear in the requirement text'] }), { status: 400 })));
    await openChangePage(); click('Approve');
    await vi.waitFor(() => { fixture.detectChanges(); expect(text()).toContain('could not be saved: The quote does not appear in the requirement text.'); });
  });

  it('Scope changes while loading: discards obsolete review summaries', async () => {
    const pending = deferred<ChangeReviewSummaryDto[]>();
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockReturnValueOnce(pending.promise).mockResolvedValueOnce([]);
    await render(); fixture.componentRef.setInput('projectRef', 'project-b'); await settle();
    pending.resolve([{ changePath: 'changes/new', name: 'new', status: 'APPROVED', total: 9, recorded: 9, approved: 9, rejected: 0, changesRequested: 0, pending: 0, capabilities: [], requirements: [] }]);
    await settle(); expect(text()).not.toContain('9 / 9 decisions');
  });

  it('Preview many changes: shows ten of each with the latest dated archives first, and Open a complete change or archive list via View archive', async () => {
    get.mockResolvedValue({ ...snapshot, files: [
      ...Array.from({ length: 12 }, (_, index) => ({ path: `changes/change-${index}/proposal.md`, content: 'Proposal', archived: false, contentHash: `${index}` })),
      ...Array.from({ length: 12 }, (_, index) => ({ path: `archive/2026-10-${String(index + 1).padStart(2, '0')}-done/proposal.md`, content: 'Archived', archived: true, contentHash: `${index}` })),
      { path: 'archive/undated/proposal.md', content: 'Archive', archived: true, contentHash: 'undated' },
    ] });
    await render();
    expect(fixture.nativeElement.querySelectorAll('.open-change')).toHaveLength(10);
    expect(fixture.nativeElement.querySelectorAll('.archive-link')).toHaveLength(10);
    expect(fixture.nativeElement.querySelectorAll('.metrics strong')[2].textContent).toBe('12');
    expect(fixture.nativeElement.querySelectorAll('.metrics strong')[3].textContent).toBe('13');
    expect(fixture.nativeElement.querySelector('.archive-link').textContent).toContain('2026-10-12');
    expect(fixture.nativeElement.querySelector('a[href="/projects/project-a/changes"]').textContent).toBe('All changes →');
    expect(fixture.nativeElement.querySelector('a[href="/projects/project-a/archive"]').textContent).toBe('View archive');
    fixture.componentInstance.sectionChange.subscribe(section => fixture.componentRef.setInput('section', section));
    click('View archive'); await settle();
    expect(fixture.nativeElement.querySelectorAll('.archive-link')).toHaveLength(13);
    expect(fixture.nativeElement.querySelector('.open-changes')).toBeNull();
    expect(fixture.nativeElement.querySelector('.baseline')).toBeNull();
    expect(text()).not.toContain('← Project overview');
    fixture.componentRef.setInput('section', 'overview'); await settle(); expect(fixture.nativeElement.querySelectorAll('.archive-link')).toHaveLength(10);
  });

  it('Read a baseline specification and toggle requirements independently', async () => {
    get.mockResolvedValue({ ...snapshot, files: [{ ...snapshot.files[0], content: '# Account\n\n## Purpose\nA purpose.\n### Requirement: `SP-P-0001` First\nFirst body.\n#### Scenario: Works\n- WHEN ready\n- THEN saved\n### Requirement: Second\nSecond body.' }] });
    await render(); click('Accountaccount');
    expect(text()).toContain('A purpose.'); expect(text()).not.toContain('Scenario: Works');
    const toggles = fixture.nativeElement.querySelectorAll('.requirement-toggle');
    expect(text()).not.toContain('First body.'); expect(text()).not.toContain('Second body.');
    toggles[0].click(); fixture.detectChanges();
    expect(text()).toContain('First body.'); expect(text()).not.toContain('Second body.'); expect(text()).toContain('Scenario: Works');
    toggles[0].click(); fixture.detectChanges(); expect(text()).not.toContain('First body.');
    click('Source'); expect(fixture.nativeElement.querySelector('pre').textContent).toContain('`SP-P-0001`');
    click('Rendered'); expect(fixture.nativeElement.querySelector('pre')).toBeNull();
    expect(text()).toContain('Decision and discussion events are not included');
  });

  it('Bookmark a saved specification and restore the prior view on popstate', async () => {
    window.history.replaceState(null, '', '?spec=specs%2Faccount%2Fspec.md');
    await render(); expect(fixture.nativeElement.querySelector('.spec-detail-grid')).toBeTruthy();
    window.history.replaceState(null, '', '/projects/project-a'); window.dispatchEvent(new PopStateEvent('popstate')); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.metrics')).toBeTruthy();
    click('Accountaccount'); expect(new URLSearchParams(location.search).get('spec')).toBe('specs/account/spec.md');
  });

  it('Compare a changed requirement: the change lists requirements, the page shows the comparison and decision, and restores from a bookmark (SP-RV-0043)', async () => {
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta] });
    const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'NOT_STARTED', total: 1, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: changeDelta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'hash', decision: 'PENDING' }] };
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([review]);
    const save = vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockResolvedValue({ ...review, requirements: [{ ...review.requirements[0], decision: 'APPROVED' }] });
    await render(); await settle(); click('new'); await settle();
    expect(fixture.nativeElement.querySelector('.comparison-main')).toBeNull(); expect(fixture.nativeElement.querySelector('.comparison-decision')).toBeNull();
    expect(new URLSearchParams(location.search).get('spec')).toBe(changeDelta.path);
    fixture.nativeElement.querySelector('.po-list .po-row:not(.po-overview)').click(); await settle();
    expect(new URLSearchParams(location.search).get('requirement')).toBe('Profile');
    expect(fixture.nativeElement.querySelector('app-requirement-page .split-row .added').textContent).toBe('Edited profile');
    expect(fixture.nativeElement.querySelector('.requirement-head').textContent).toContain('Modified');
    click('Approve'); await settle();
    expect(save).toHaveBeenCalledWith(expect.objectContaining({ commitSha: 'commit-a', recordRequirementDecisionRequest: { path: changeDelta.path, requirement: 'Profile', decision: 'APPROVED' } }));
    await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.requirement-head').textContent).toContain('Approved'); });
    await render(); await settle();
    expect(fixture.nativeElement.querySelector('app-requirement-page app-change-comparison')).toBeTruthy();
  });

  it('Jump to a thread from the drawer: opens its requirement page with the thread in the side panel (SP-C-0008)', async () => {
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, changeDelta] });
    vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([{ changePath: 'changes/new', name: 'new', status: 'NOT_STARTED', total: 1, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: changeDelta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'hash', decision: 'PENDING' }] }]);
    vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([baselineThread('t7', 'OPEN', { path: changeDelta.path })]);
    await render(); await settle(); click('new'); await settle();
    await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.thread-totals')).not.toBeNull(); });
    click('1 open'); fixture.nativeElement.querySelector('.drawer-list .thread-link').click(); await settle();
    expect(new URLSearchParams(location.search).get('requirement')).toBe('Profile'); expect(new URLSearchParams(location.search).get('thread')).toBe('t7');
    expect(fixture.nativeElement.querySelector('.requirement-workspace app-change-request-thread')).not.toBeNull();
  });

  describe('Change requirement page (SP-RV-0043, SP-C-0007, SP-C-0009, SP-C-0012)', () => {
    const delta = { ...changeDelta, content: '## MODIFIED Requirements\n### Requirement: Profile\nEdited profile\n#### Scenario: Save\n- WHEN saved twice\n- THEN kept' };
    const review: ChangeReviewSummaryDto = { changePath: 'changes/new', name: 'new', status: 'NOT_STARTED', total: 1, recorded: 0, approved: 0, rejected: 0, changesRequested: 0, pending: 1,
      capabilities: ['account'], requirements: [{ path: delta.path, requirement: 'Profile', contentVersion: 1, contentHash: 'hash', decision: 'PENDING' }] };
    const param = (name: string) => new URLSearchParams(location.search).get(name);
    const panel = () => fixture.nativeElement.querySelector('.requirement-workspace') as HTMLElement;
    beforeEach(() => {
      get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, delta] });
      vi.mocked(ReviewApi.prototype.listChangeReviews).mockResolvedValue([review]);
    });

    it('Marker opens its thread in the side panel', async () => {
      vi.mocked(CommentApi.prototype.listChangeRequestThreads).mockResolvedValue([baselineThread('t8', 'OPEN', { path: delta.path, quote: 'Edited profile' })]);
      await openChangePage();
      await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('app-requirement-page .thread-marker')).not.toBeNull(); });
      fixture.nativeElement.querySelector('app-requirement-page .thread-marker').click(); fixture.detectChanges();
      expect(param('thread')).toBe('t8'); expect(panel().querySelector('app-change-request-thread')).not.toBeNull();
    });

    it('Request a change on a scenario: opens the draft with the scenario quoted', async () => {
      await openChangePage();
      (fixture.nativeElement.querySelector('app-requirement-page .scenario-request') as HTMLButtonElement).click(); fixture.detectChanges();
      expect((panel().querySelector('input[value="CHANGES_REQUESTED"]') as HTMLInputElement).checked).toBe(true);
      expect(panel().textContent).toContain('Scenario: Save');
    });

    it('Ask a question about a change requirement: starts a discussion from the side panel', async () => {
      const created = baselineThread('d2', 'OPEN', { kind: 'DISCUSSION', path: delta.path });
      const start = vi.spyOn(CommentApi.prototype, 'startDiscussionThread').mockResolvedValue(created);
      await openChangePage(); click('Start a discussion');
      const body = panel().querySelector('#requirement-discussion') as HTMLTextAreaElement; body.value = 'Refunds?'; body.dispatchEvent(new Event('input')); fixture.detectChanges();
      click('Start discussion'); await settle();
      expect(start).toHaveBeenCalledWith(expect.objectContaining({ startDiscussionThreadRequest: { path: delta.path, requirement: 'Profile', body: 'Refunds?' } }));
      await vi.waitFor(() => { fixture.detectChanges(); expect(param('thread')).toBe('d2'); });
    });

    it('Restore a PR requirement: reloads the PR revision and its requirement page', async () => {
      const prDelta = { ...delta };
      vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [{ ...pr(42), files: [...pr(42).files, prDelta] }] });
      const versions = vi.mocked(ReviewApi.prototype.listRequirementVersions);
      window.history.replaceState(null, '', `/projects/project-a?spec=${encodeURIComponent(delta.path)}&pr=42&head=pr-head-42&repository=1234&requirement=Profile`);
      await render(); await settle(); await settle();
      expect(fixture.nativeElement.querySelector('app-requirement-page app-change-comparison')).toBeTruthy();
      expect(versions).toHaveBeenCalledWith(expect.objectContaining({ commitSha: 'pr-head-42', path: delta.path, requirement: 'Profile', pullRequest: 42, sourceRepository: 1234 }));
    });
  });

  it('Archived change uses the change columns: its list opens a read-only requirement page', async () => {
    const archived = { path: 'archive/2026-10-02-edit/specs/account/spec.md', content: '## MODIFIED Requirements\n### Requirement: Profile\nSecond', archived: true, contentHash: 'a2' };
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, archived] });
    await render(); await settle(); fixture.nativeElement.querySelector('.archive-link').click(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('.po-list .po-group')?.textContent).toContain('account');
    await openArchivedRequirement();
    expect(fixture.nativeElement.querySelector('app-requirement-page')).not.toBeNull();
    expect(fixture.nativeElement.querySelector('.requirement-page-actions')).toBeNull();
  });

  it('Bookmark an archived comparison: opens from the archive list and restores on reload', async () => {
    const archived = { path: 'archive/2026-10-02-edit/specs/account/spec.md', content: '## MODIFIED Requirements\n### Requirement: Profile\nSecond', archived: true, contentHash: 'a2' };
    const earlier = { path: 'archive/2026-10-01-start/specs/account/spec.md', content: '## ADDED Requirements\n### Requirement: Profile\nFirst', archived: true, contentHash: 'a1' };
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, archived, earlier] });
    await render(); await settle(); fixture.nativeElement.querySelector('.archive-link').click(); fixture.detectChanges(); await openArchivedRequirement();
    expect(fixture.nativeElement.querySelector('.split-row .removed').textContent).toBe('First');
    expect(fixture.nativeElement.querySelector('.split-row .added').textContent).toBe('Second');
    expect(new URLSearchParams(location.search).get('spec')).toBe(archived.path);
    await render(); await settle(); expect(fixture.nativeElement.querySelector('.split-row .removed').textContent).toBe('First');
  });

  it('Archived comparison uses the baseline saved from Git history (SP-O-0008)', async () => {
    const archived = { path: 'archive/2026-10-02-edit/specs/account/spec.md', content: '## MODIFIED Requirements\n### Requirement: Profile\nSecond', archived: true, contentHash: 'a2' };
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, archived] });
    const prior = vi.mocked(OpenSpecApi.prototype.getOpenSpecPriorSpecs).mockResolvedValue([{ path: 'specs/account/spec.md', available: true, content: '### Requirement: Profile\nFrom history' }]);
    await render(); await settle(); fixture.nativeElement.querySelector('.archive-link').click(); fixture.detectChanges(); await settle(); await openArchivedRequirement();
    expect(prior).toHaveBeenCalledWith({ ref: 'project-a', commitSha: 'commit-a', archive: '2026-10-02-edit' });
    await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('.split-row .removed')?.textContent).toBe('From history'); });
  });

  it('Archived comparison never uses an unordered same-day archive as earlier text (SP-RV-0006)', async () => {
    const archived = { path: 'archive/2026-10-02-edit/specs/account/spec.md', content: '## MODIFIED Requirements\n### Requirement: Profile\nSecond', archived: true, contentHash: 'a2' };
    const sameDay = { path: 'archive/2026-10-02-zzz/specs/account/spec.md', content: '## MODIFIED Requirements\n### Requirement: Profile\nSame day', archived: true, contentHash: 'a3' };
    const earlier = { path: 'archive/2026-10-01-start/specs/account/spec.md', content: '## ADDED Requirements\n### Requirement: Profile\nFirst', archived: true, contentHash: 'a1' };
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, archived, sameDay, earlier] });
    await render(); await settle(); fixture.nativeElement.querySelector('.archive-link').click(); fixture.detectChanges(); await openArchivedRequirement();
    expect(text()).toContain('Changed by another change archived on the same day'); expect(text()).not.toContain('Same day');
    expect(fixture.nativeElement.querySelector('.split-row .removed')).toBeNull();
  });

  it('Open related changes and archived versions from a spec: shows the comparison without a refresh', async () => {
    const delta = { path: 'changes/new/specs/account/spec.md', content: '## ADDED Requirements\n### Requirement: Delta\nSaved delta', archived: false, contentHash: 'delta' };
    get.mockResolvedValue({ ...snapshot, files: [...snapshot.files, delta, { ...delta, path: 'archive/old/specs/account/spec.md', archived: true }] });
    const state = () => fixture.componentInstance as unknown as Record<string, () => unknown>;
    const opened = () => ({ change: state()['selectedChange'](), file: (state()['selectedFile']() as { path: string } | null)?.path });
    const afterRefresh = () => { const before = opened(); (fixture.componentInstance as unknown as { restoreSelectedSpec(): void }).restoreSelectedSpec(); fixture.detectChanges(); return [before, opened()]; };
    await render(); click('Accountaccount');
    click('new↗');
    expect(fixture.nativeElement.querySelector('app-change-comparison')).toBeTruthy(); expect(text()).toContain('Delta');
    const [related, relatedRestored] = afterRefresh(); expect(related).toEqual(relatedRestored); expect(related.file).toBe(delta.path);
    fixture.nativeElement.querySelector('.nav-all').click(); fixture.detectChanges(); click('Accountaccount');
    fixture.nativeElement.querySelector('ds-versions-panel .version-entry').click(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('app-change-comparison')).toBeTruthy();
    const [version, versionRestored] = afterRefresh(); expect(version).toEqual(versionRestored); expect(version.file).toBe('archive/old/specs/account/spec.md');
    expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a');
  });

  it('Rendered content contains HTML or unsafe links without executable markup', async () => {
    get.mockResolvedValue({ ...snapshot, files: [{ ...snapshot.files[0], content: '### Requirement: Safe\n<script>alert(1)</script>\n[unsafe](javascript:alert(1))\n<img src=x onerror=alert(1)>' }] });
    await render(); click('Accountaccount'); fixture.nativeElement.querySelector('.requirement-toggle').click(); fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('script, img, a[href^="javascript:"]')).toBeNull();
    expect(text()).toContain('<script>');
  });

  function pr(number: number) {
    return { number, title: `Proposed change ${number}`, url: `https://github.com/team/repo/pull/${number}`, draft: true, state: 'OPEN' as const,
      headSha: `pr-head-${number}`, headRef: 'feature', baseRef: 'main', repositoryId: 1234, headRepositoryId: 1234, updatedAt: new Date('2026-10-16'),
      files: [{ path: 'changes/new/proposal.md', content: `PR ${number} proposal`, archived: false, contentHash: 'pr' }] };
  }

  it('PR candidates and main changes overlap: keeps independent PR cards and suppresses the main duplicate', async () => {
    vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [pr(1), pr(2)] });
    await render();
    expect(fixture.nativeElement.querySelectorAll('.open-change')).toHaveLength(2);
    expect(text()).toContain('Proposed change 1'); expect(text()).toContain('Proposed change 2'); expect(text()).toContain('Draft');
    expect(fixture.nativeElement.querySelector('a[href="https://github.com/team/repo/pull/1"]').rel).toContain('noopener');
  });

  it('PR import failed: names the PR and its error, and reviews only PRs with a saved version', async () => {
    vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [
      pr(42), { ...pr(80), files: [], error: 'GitHub PR changed-file limit prevents a complete import' }, { ...pr(43), error: 'A PR changed during discovery; retry synchronization' }] });
    await render();
    expect(text()).toContain('PR #80 could not be updated: GitHub PR changed-file limit prevents a complete import It has no saved version yet.');
    expect(text()).toContain('PR #43 could not be updated: A PR changed during discovery; retry synchronization Its last saved version is shown.');
    expect(text()).not.toContain('PR #42 could not be updated');
    expect(ReviewApi.prototype.listChangeReviews).toHaveBeenCalledWith(expect.objectContaining({ pullRequest: 43 }));
    expect(ReviewApi.prototype.listChangeReviews).not.toHaveBeenCalledWith(expect.objectContaining({ pullRequest: 80 }));
  });

  it('PR preview limit: exposes all independently sourced candidates through All changes', async () => {
    vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: Array.from({ length: 12 }, (_, index) => pr(index + 1)) });
    await render(); expect(fixture.nativeElement.querySelectorAll('.open-change')).toHaveLength(10);
    fixture.componentInstance.sectionChange.subscribe(section => fixture.componentRef.setInput('section', section));
    click('All changes →'); await settle(); expect(fixture.nativeElement.querySelectorAll('.open-change')).toHaveLength(12);
  });

  it('Browse PR without baseline: opens saved source and does not invent baseline figures', async () => {
    list.mockResolvedValue([]);
    vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [pr(42)] });
    await render(); expect(text()).toContain('Baseline figures are unavailable'); expect(fixture.nativeElement.querySelector('.metrics')).toBeNull();
    fixture.nativeElement.querySelector('.change-link').click(); await settle();
    expect(fixture.nativeElement.querySelector('pre').textContent).toBe('PR 42 proposal'); expect(text()).toContain('pr-head-42');
    expect(ReviewApi.prototype.listChangeReviews).toHaveBeenCalledWith(expect.objectContaining({ pullRequest: 42, sourceRepository: 1234, commitSha: 'pr-head-42' }));
  });

  it('Refresh discovers PRs even when the default branch is unchanged', async () => {
    await render();
    vi.mocked(OpenSpecPullRequestApi.prototype.syncOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [pr(42)] });
    click('Refresh'); await settle();
    expect(text()).toContain('Proposed change 42'); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a');
  });

  it('Only baseline refresh succeeds: keeps saved PR content and reports its separate failure', async () => {
    vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [pr(42)] });
    await render();
    vi.mocked(OpenSpecPullRequestApi.prototype.syncOpenSpecChangePullRequests).mockRejectedValue(new Error('offline'));
    click('Refresh'); await settle();
    expect(text()).toContain('Couldn’t refresh changes. Showing saved data.'); expect(text()).toContain('Proposed change 42'); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a');
  });

  it('Only PR refresh succeeds: updates PR cards while retaining the baseline with its error', async () => {
    await render(); sync.mockRejectedValue(new Error('offline'));
    vi.mocked(OpenSpecPullRequestApi.prototype.syncOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [pr(42)] });
    click('Refresh'); await settle();
    expect(text()).toContain('Couldn’t refresh changes. Showing saved data.'); expect(text()).toContain('Proposed change 42'); expect(fixture.componentInstance['snapshot']()?.sourceCommitSha).toBe('commit-a');
  });

  it('Late PR response cannot populate another project', async () => {
    const pending = deferred<{ available: boolean; pullRequests: ReturnType<typeof pr>[] }>();
    vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockReturnValueOnce(pending.promise).mockResolvedValue({ available: true, pullRequests: [] });
    await render(); fixture.componentRef.setInput('projectRef', 'project-b'); await settle();
    pending.resolve({ available: true, pullRequests: [pr(42)] }); await settle(); expect(text()).not.toContain('Proposed change 42');
  });

  it('Retry PR changes starts discovery again and clears the saved failure without refreshing the baseline', async () => {
    vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: false, pullRequests: [], error: 'GitHub denied PR discovery (HTTP 403).' });
    vi.mocked(OpenSpecPullRequestApi.prototype.syncOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [pr(42)] });
    await render(); expect(text()).toContain('Couldn’t refresh changes. Showing saved data.'); expect(text()).not.toContain('HTTP 403');
    click('Retry'); await settle();
    expect(OpenSpecPullRequestApi.prototype.syncOpenSpecChangePullRequests).toHaveBeenCalledTimes(1);
    expect(sync).not.toHaveBeenCalled(); expect(text()).toContain('Proposed change 42'); expect(text()).not.toContain('HTTP 403');
  });

  describe('PR approval confirmation and GitHub status (SP-RV-0058, SP-RV-0059)', () => {
    const delta = { ...changeDelta, content: '## MODIFIED Requirements\n### Requirement: Profile\nEdited profile' };
    const second = { path: 'changes/other/specs/project/spec.md', content: '## ADDED Requirements\n### Requirement: Owner\nSaved owner', archived: false, contentHash: 'other' };
    const summary = (name: string, path: string, requirement: string, decision: 'PENDING' | 'APPROVED' | 'REJECTED'): ChangeReviewSummaryDto => ({
      changePath: `changes/${name}`, name, status: decision === 'APPROVED' ? 'APPROVED' : 'NOT_STARTED', total: 1, recorded: decision === 'PENDING' ? 0 : 1, approved: decision === 'APPROVED' ? 1 : 0,
      rejected: decision === 'REJECTED' ? 1 : 0, changesRequested: 0, pending: decision === 'PENDING' ? 1 : 0, capabilities: ['account'],
      requirements: [{ path, requirement, contentVersion: 1, contentHash: 'hash', decision }] });
    const notice = () => fixture.nativeElement.querySelector('ds-alert.ds-alert--success') as HTMLElement | null;
    const status = () => (fixture.nativeElement.querySelector('.pr-approval') as HTMLElement | null)?.textContent?.trim() ?? null;
    let approval: ReturnType<typeof vi.spyOn>;
    let record: ReturnType<typeof vi.spyOn>;

    /** Opens PR 42's Profile requirement page; {@code other} is the decision on the PR's second change. */
    async function openPrRequirement(profile: 'PENDING' | 'APPROVED', other: 'PENDING' | 'APPROVED' | 'REJECTED') {
      vi.mocked(OpenSpecPullRequestApi.prototype.listOpenSpecChangePullRequests).mockResolvedValue({ available: true, pullRequests: [{ ...pr(42), files: [...pr(42).files, delta, second] }] });
      vi.mocked(ReviewApi.prototype.listChangeReviews).mockImplementation(async request => request.pullRequest === 42
        ? [summary('new', delta.path, 'Profile', profile), summary('other', second.path, 'Owner', other)] : []);
      window.history.replaceState(null, '', `/projects/project-a?spec=${encodeURIComponent(delta.path)}&pr=42&head=pr-head-42&repository=1234&requirement=Profile`);
      await render(); await settle(); await settle();
    }

    beforeEach(() => {
      approval = vi.spyOn(ReviewApi.prototype, 'getPullRequestApproval').mockResolvedValue({ status: 'NONE' });
      record = vi.spyOn(ReviewApi.prototype, 'recordRequirementDecision').mockResolvedValue(summary('new', delta.path, 'Profile', 'APPROVED'));
    });

    it('Last requirement of the PR approved: confirms on the page without moving and shows Sending', async () => {
      await openPrRequirement('PENDING', 'APPROVED');
      expect(approval).toHaveBeenCalledWith({ ref: 'project-a', commitSha: 'pr-head-42', pullRequest: 42, sourceRepository: 1234 });
      expect(status()).toBeNull();
      click('Approve'); await settle();
      expect(record).toHaveBeenCalledWith(expect.objectContaining({ pullRequest: 42, sourceRepository: 1234 }));
      await vi.waitFor(() => { fixture.detectChanges(); expect(notice()?.textContent).toContain('All requirements of PR #42 are approved. Specmorrow will approve the pull request on GitHub.'); });
      expect(notice()?.getAttribute('role')).toBe('status');
      expect(new URLSearchParams(location.search).get('requirement')).toBe('Profile');
      expect(status()).toBe('Sending approval to GitHub');
    });

    it('Back to changes: opens the Changes section and removes the confirmation', async () => {
      await openPrRequirement('PENDING', 'APPROVED');
      const sections: string[] = []; fixture.componentInstance.sectionChange.subscribe(section => sections.push(section));
      click('Approve'); await settle();
      await vi.waitFor(() => { fixture.detectChanges(); expect(notice()).not.toBeNull(); });
      click('Back to changes');
      expect(sections).toContain('changes'); expect(notice()).toBeNull();
      expect(fixture.nativeElement.querySelector('app-requirement-page')).toBeNull();
    });

    it('Dismiss: removes the confirmation and reads the GitHub status again', async () => {
      await openPrRequirement('PENDING', 'APPROVED');
      click('Approve'); await settle();
      await vi.waitFor(() => { fixture.detectChanges(); expect(notice()).not.toBeNull(); });
      approval.mockResolvedValue({ status: 'SUBMITTED' });
      click('Dismiss');
      expect(notice()).toBeNull();
      await vi.waitFor(() => { fixture.detectChanges(); expect(status()).toBe('Approved on GitHub'); });
    });

    it('PR not yet fully approved: shows no confirmation', async () => {
      await openPrRequirement('PENDING', 'REJECTED');
      click('Approve'); await settle();
      expect(record).toHaveBeenCalled(); expect(notice()).toBeNull(); expect(status()).toBeNull();
    });

    it('PR already fully approved: approving again shows no confirmation', async () => {
      await openPrRequirement('APPROVED', 'APPROVED');
      (fixture.componentInstance as unknown as { recordDecision(requirement: unknown, decision: string): Promise<void> })
        .recordDecision(summary('new', delta.path, 'Profile', 'APPROVED').requirements[0], 'APPROVED');
      await settle();
      expect(record).toHaveBeenCalled(); expect(notice()).toBeNull();
    });

    it('Baseline decision: shows no confirmation', async () => {
      const baseline: ChangeReviewSummaryDto = { ...summary('account', 'specs/account/spec.md', 'Profile', 'PENDING'), changePath: 'specs/account' };
      vi.mocked(ReviewApi.prototype.listBaselineReviews).mockResolvedValue([baseline]);
      record.mockResolvedValue({ ...baseline, status: 'APPROVED', requirements: [{ ...baseline.requirements[0], decision: 'APPROVED' }] });
      window.history.replaceState(null, '', `/projects/project-a?spec=${encodeURIComponent('specs/account/spec.md')}&requirement=Profile`);
      await render(); await settle();
      click('Approve'); await settle();
      expect(record).toHaveBeenCalled(); expect(notice()).toBeNull();
    });

    it.each([
      ['SUBMITTED', 'Approved on GitHub'],
      ['SKIPPED', 'Not sent to GitHub: the pull request was closed, merged or changed'],
      ['REFUSED', 'GitHub refused the approval'],
    ] as const)('GitHub status %s: the PR change page shows "%s"', async (outcome, label) => {
      approval.mockResolvedValue({ status: outcome });
      await openPrRequirement('APPROVED', 'APPROVED');
      await vi.waitFor(() => { fixture.detectChanges(); expect(status()).toBe(label); });
    });

    it('GitHub status NONE without a completing decision: the PR change page shows no status', async () => {
      await openPrRequirement('APPROVED', 'APPROVED');
      expect(approval).toHaveBeenCalled(); expect(status()).toBeNull();
    });
  });

});
