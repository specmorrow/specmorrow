import { vi } from 'vitest';
import { ProjectApi, GitHubApi, OpenSpecApi, AccountApi, OpenSpecPullRequestApi, type ProjectDto } from '@core/api/generated';
import { type ComponentFixture, TestBed } from '@angular/core/testing';
import { AuthenticationService } from '@core/auth/authentication';
import { WorkspacePage } from './workspace-page';

describe('WorkspacePage navigation', () => {
  beforeEach(() => {
    window.history.replaceState({}, '', '/settings/projects');
    TestBed.configureTestingModule({
      imports: [WorkspacePage],
      providers: [{ provide: AuthenticationService, useValue: {
        user: () => ({ profile: { sub: 'user-1', realm_access: { roles: ['ADMIN'] } }, access_token: 'token' }),
        error: () => '',
        signOut: () => undefined,
      } }],
    });
  });

  afterEach(() => {
    TestBed.resetTestingModule();
    window.history.replaceState({}, '', '/');
  });

  it('restores the settings tab from its path on page load', async () => {
    const fixture = TestBed.createComponent(WorkspacePage);
    await fixture.whenStable();

    expect(window.location.pathname).toBe('/settings/projects');
    expect(fixture.nativeElement.querySelector('.settings-tabs [role="tab"][aria-selected="true"]')?.textContent).toContain('Projects');
  });

  it('updates the path when selecting a settings tab', async () => {
    window.history.replaceState({}, '', '/settings/profile');
    const fixture = TestBed.createComponent(WorkspacePage);
    await fixture.whenStable();

    fixture.nativeElement.querySelector('.settings-tabs [role="tab"]:nth-child(2)').click();

    expect(window.location.pathname).toBe('/settings/projects');
  });

  it('returns to the project overview after navigating away from an open form', async () => {
    window.history.replaceState({}, '', '/settings/projects');
    const fixture = TestBed.createComponent(WorkspacePage);
    await fixture.whenStable();
    fixture.detectChanges();

    fixture.nativeElement.querySelector('.settings-heading button').click();
    fixture.detectChanges();
    expect(fixture.nativeElement.querySelector('#project-form-title')?.textContent).toContain('Create a project');

    fixture.nativeElement.querySelector('.settings-tabs [role="tab"]:first-child').click();
    fixture.nativeElement.querySelector('.settings-tabs [role="tab"]:nth-child(2)').click();
    fixture.detectChanges();

    expect(fixture.nativeElement.querySelector('#project-form-title')).toBeNull();
    expect(fixture.nativeElement.querySelector('#workspace-title')?.textContent).toContain('Projects');
  });
});

describe('project overview navigation scenarios', () => {
  let roles: string[];
  beforeEach(() => {
    roles = ['USER'];
    vi.spyOn(ProjectApi.prototype, 'listProjects').mockResolvedValue([{ internalRef: 'project-a', name: 'Alpha', canManage: false, member: true }, { internalRef: 'project-b', name: 'Beta', canManage: false, member: true }]);
    vi.spyOn(ProjectApi.prototype, 'getProject').mockImplementation(async ({ ref }) => ({ internalRef: ref, name: ref === 'project-a' ? 'Alpha' : 'Beta', canManage: false, member: true }));
    vi.spyOn(GitHubApi.prototype, 'getGitHubConnection').mockResolvedValue({ connected: false });
    vi.spyOn(OpenSpecApi.prototype, 'listOpenSpecSnapshots').mockResolvedValue([]);
    TestBed.configureTestingModule({ imports: [WorkspacePage], providers: [{ provide: AuthenticationService, useValue: {
      user: () => ({ profile: { sub: 'user', realm_access: { roles } }, access_token: 'token' }), error: () => '', signOut: () => undefined,
    } }] });
    window.history.replaceState({}, '', '/');
  });
  afterEach(() => { TestBed.resetTestingModule(); vi.restoreAllMocks(); window.history.replaceState({}, '', '/'); localStorage.clear(); });
  const settled = async (fixture: ComponentFixture<WorkspacePage>) => { await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.textContent).not.toMatch(/Loading/); }); };
  const click = (fixture: ComponentFixture<WorkspacePage>, label: string) => {
    const button = [...fixture.nativeElement.querySelectorAll('button')].find((item) => item.textContent.trim() === label) as HTMLButtonElement;
    expect(button, label).toBeTruthy(); button.click(); fixture.detectChanges();
  };
  it('Automatically opens the only accessible project and replaces the landing history entry', async () => {
    vi.mocked(ProjectApi.prototype.listProjects).mockResolvedValue([{ internalRef: 'project-a', name: 'Alpha', canManage: false, member: true }]);
    const replace = vi.spyOn(window.history, 'replaceState');
    const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a');
    expect(replace).toHaveBeenCalledWith({}, '', '/projects/project-a');
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Alpha');
    (fixture.nativeElement.querySelector('.nav-footer button') as HTMLButtonElement).click(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a');
  });
  it('A late single-project response does not leave the selected workspace section', async () => {
    let resolve!: (projects: ProjectDto[]) => void;
    vi.mocked(ProjectApi.prototype.listProjects).mockReturnValue(new Promise(done => { resolve = done; }));
    const fixture = TestBed.createComponent(WorkspacePage); fixture.detectChanges();
    window.history.pushState({}, '', '/reviews'); window.dispatchEvent(new PopStateEvent('popstate'));
    resolve([{ internalRef: 'project-a', name: 'Alpha', canManage: false, member: true }]);
    await fixture.whenStable(); fixture.detectChanges();
    expect(window.location.pathname).toBe('/reviews');
    expect(fixture.nativeElement.querySelector('app-project-overview .po-away app-my-reviews-page')).toBeTruthy();
  });
  it('Keep the project navigator in other sections: My reviews, Analytics and Settings show beside it and a navigator choice returns to the project', async () => {
    window.history.replaceState({}, '', '/projects/project-a');
    const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    click(fixture, 'Analytics'); await settled(fixture);
    expect(window.location.pathname).toBe('/analytics');
    expect(fixture.nativeElement.querySelector('.po-away app-analytics-page')).toBeTruthy();
    expect(fixture.nativeElement.querySelector('.po-nav #tab-nav-specs')).toBeTruthy();
    (fixture.nativeElement.querySelector('#tab-nav-changes') as HTMLButtonElement).click(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a/changes');
    expect(fixture.nativeElement.querySelector('.po-away')).toBeNull();
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Changes');
  });
  it('Open or refresh a project bookmark: restores the matching project', async () => {
    window.history.replaceState({}, '', '/projects/project-a'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a'); expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Alpha');
  });
  it('SP-RV-0011 Open and revisit analytics: reload and history restore Review progress for all accessible projects', async () => {
    vi.spyOn(OpenSpecPullRequestApi.prototype, 'listOpenSpecChangePullRequests').mockResolvedValue({ available: false, pullRequests: [] });
    window.history.replaceState({}, '', '/analytics'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Review progress');
    expect(fixture.nativeElement.querySelector('[aria-current="page"]')?.textContent).toContain('Analytics');
    expect((fixture.nativeElement.querySelector('#analytics-scope') as HTMLSelectElement).value).toBe('');
    window.history.pushState({}, '', '/'); window.dispatchEvent(new PopStateEvent('popstate')); await settled(fixture);
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Overview');
    window.history.pushState({}, '', '/analytics'); window.dispatchEvent(new PopStateEvent('popstate')); await settled(fixture);
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Review progress');
  });
  it('Browse projects: the landing lists projects only in the main content and opens one', async () => {
    window.history.replaceState({}, '', '/'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.querySelector('.workspace-nav').textContent).not.toContain('Alpha');
    expect(fixture.nativeElement.querySelector('.workspace-nav h2')).toBeNull();
    expect(fixture.nativeElement.querySelector('.workspace-content').textContent).toContain('Alpha');
    click(fixture, 'Open project'); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a');
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Alpha');
    expect(fixture.nativeElement.querySelector('.workspace-topbar').textContent).not.toContain('Alpha'); expect(fixture.nativeElement.querySelector('.po-nav').textContent).not.toContain('Alpha');
  });
  it('Reach a workspace section: Analytics in the navigator footer opens its view, also from a project', async () => {
    vi.spyOn(OpenSpecPullRequestApi.prototype, 'listOpenSpecChangePullRequests').mockResolvedValue({ available: false, pullRequests: [] });
    window.history.replaceState({}, '', '/projects/project-a'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.querySelector('app-project-overview .nav-footer')).toBeTruthy();
    click(fixture, 'Analytics'); await settled(fixture);
    expect(window.location.pathname).toBe('/analytics'); expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Review progress');
  });
  it('Open my profile and sign out: the name menu offers My profile and Sign out', async () => {
    vi.spyOn(AccountApi.prototype, 'getMyAccount').mockRejectedValue(new Error('offline'));
    const auth = TestBed.inject(AuthenticationService); const signOut = vi.spyOn(auth, 'signOut');
    const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    const menu = fixture.nativeElement.querySelector('.user-button') as HTMLButtonElement;
    expect(menu.getAttribute('aria-expanded')).toBe('false'); menu.click(); fixture.detectChanges();
    expect([...fixture.nativeElement.querySelectorAll('[role="menuitem"]')].map((item) => item.textContent.trim())).toEqual(['My profile', 'Sign out']);
    click(fixture, 'My profile'); await settled(fixture);
    expect(window.location.pathname).toBe('/settings/profile'); expect(fixture.nativeElement.querySelector('[role="menu"]')).toBeNull();
    menu.click(); fixture.detectChanges(); click(fixture, 'Sign out');
    expect(signOut).toHaveBeenCalled();
  });
  it('The menu has no Specs item and an old /specs bookmark opens the workspace overview', async () => {
    window.history.replaceState({}, '', '/specs'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect([...fixture.nativeElement.querySelectorAll('.menu-item')].map((item) => item.textContent.trim())).not.toContain('Specs');
    expect(window.location.pathname).toBe('/'); expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Overview');
  });
  it('Navigate project history: restores the project from popstate', async () => {
    window.history.replaceState({}, '', '/projects/project-a'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    window.history.pushState({}, '', '/projects/project-b'); window.dispatchEvent(new PopStateEvent('popstate')); await settled(fixture); expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Beta');
    window.history.replaceState({}, '', '/projects/project-a'); window.dispatchEvent(new PopStateEvent('popstate')); await settled(fixture); expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Alpha');
  });
  it.each(['/', '/settings/projects'])('Member opens a project from %s without an edit action', async path => {
    window.history.replaceState({}, '', path); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.textContent).not.toContain('Edit'); click(fixture, 'Open project'); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a'); expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Alpha');
  });
  it('Collapse the navigator: the logo toggles an icon rail that is remembered and keeps Specs and Changes reachable', async () => {
    window.history.replaceState({}, '', '/projects/project-a'); let fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    const logo = () => fixture.nativeElement.querySelector('.topbar-brand') as HTMLButtonElement;
    expect(logo().getAttribute('aria-expanded')).toBe('true'); expect(logo().getAttribute('aria-label')).toBe('SpecMorrow, collapse menu');
    logo().click(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a');
    expect(fixture.nativeElement.querySelector('.workspace-frame').classList).toContain('nav-collapsed');
    expect(logo().getAttribute('aria-expanded')).toBe('false');
    expect(fixture.nativeElement.querySelector('.po-nav [role="tab"]')).toBeNull();
    const rail = [...fixture.nativeElement.querySelectorAll('.po-rail-item')] as HTMLButtonElement[];
    expect(rail.map(item => [item.getAttribute('aria-label'), item.getAttribute('aria-current')])).toEqual([['Specs, 0', 'page'], ['Changes, 0', null]]);
    rail[1].click(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a/changes');
    expect([...fixture.nativeElement.querySelectorAll('.nav-footer .nav-label')].map((label) => label.textContent)).toEqual(['Projects', 'Analytics', 'Settings']);

    fixture.destroy(); fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.querySelector('.workspace-frame').classList).toContain('nav-collapsed');
    logo().click(); fixture.detectChanges(); await settled(fixture);
    expect(fixture.nativeElement.querySelector('.po-nav [role="tab"]')).toBeTruthy();
    expect(localStorage.getItem('specmorrow.navCollapsed')).toBe('false');
  });

  it('Return to the workspace: Projects in the navigator footer displays the accessible-project list', async () => {
    window.history.replaceState({}, '', '/projects/project-a'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.querySelector('app-project-overview')?.textContent).not.toContain('← All projects');
    (fixture.nativeElement.querySelector('.nav-footer button') as HTMLButtonElement).click(); fixture.detectChanges(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/'); expect(fixture.nativeElement.textContent).toContain('Open project');
  });
  it.each([true, false])('User has no projects: creation is offered only to administrators, admin=%s', async admin => {
    roles = admin ? ['ADMIN'] : ['USER']; vi.mocked(ProjectApi.prototype.listProjects).mockResolvedValue([]);
    const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture); expect(fixture.nativeElement.textContent).toContain('No projects yet');
    expect(fixture.nativeElement.textContent.includes('New project')).toBe(admin);
    if (admin) { click(fixture, 'New project'); expect(window.location.pathname).toBe('/settings/projects'); expect(fixture.nativeElement.querySelector('#project-form-title')).toBeTruthy(); }
  });
  it('Project list request fails: offers a working retry', async () => {
    vi.mocked(ProjectApi.prototype.listProjects).mockRejectedValueOnce(new Error('network')); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.querySelector('[role="alert"]').textContent).toContain('Projects could not be loaded'); click(fixture, 'Retry'); await settled(fixture); expect(fixture.nativeElement.textContent).toContain('Open project');
  });
  it.each([['/changes', 'Changes'], ['/missing', 'Overview'], ['/settings/accounts', 'My profile']])('Existing paths remain available: %s', async (path, heading) => {
    vi.spyOn(AccountApi.prototype, 'getMyAccount').mockRejectedValue(new Error('offline'));
    window.history.replaceState({}, '', path); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture); expect(fixture.nativeElement.querySelector('h1').textContent).toBe(heading);
  });
  it('Manager opens settings from the overview: opens the existing project edit form', async () => {
    vi.mocked(ProjectApi.prototype.getProject).mockResolvedValue({ internalRef: 'project-a', name: 'Alpha', canManage: true, member: true });
    vi.spyOn(ProjectApi.prototype, 'listProjectMembers').mockResolvedValue([]);
    vi.spyOn(AccountApi.prototype, 'listAccounts').mockResolvedValue([]);
    vi.spyOn(GitHubApi.prototype, 'listGitHubApps').mockResolvedValue([]);
    window.history.replaceState({}, '', '/projects/project-a'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    click(fixture, 'Project settings'); await settled(fixture);
    expect(window.location.pathname).toBe('/settings/projects'); expect(fixture.nativeElement.querySelector('#project-form-title').textContent).toContain('Edit project');
    expect(fixture.nativeElement.querySelector('#project-name').value).toBe('Alpha');
    expect(fixture.nativeElement.querySelector('app-project-members')).toBeTruthy();
    expect(ProjectApi.prototype.listProjectMembers).toHaveBeenCalledWith({ ref: 'project-a' });
  });

  it('Choose a configured GitHub App: lists configured Apps without App or installation ID entry', async () => {
    vi.mocked(ProjectApi.prototype.getProject).mockResolvedValue({ internalRef: 'project-a', name: 'Alpha', canManage: true, member: true });
    vi.spyOn(ProjectApi.prototype, 'listProjectMembers').mockResolvedValue([]);
    vi.spyOn(AccountApi.prototype, 'listAccounts').mockResolvedValue([]);
    vi.spyOn(GitHubApi.prototype, 'listGitHubApps').mockResolvedValue(['app-one', 'app-two']);
    window.history.replaceState({}, '', '/projects/project-a'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    click(fixture, 'Project settings'); await settled(fixture);
    await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelectorAll('#github-app-id option[value^="app-"]')).toHaveLength(2); });
    expect([...fixture.nativeElement.querySelectorAll('.github-form input')].map((input) => input.id)).toEqual(['github-owner', 'github-repository']);
    expect(fixture.nativeElement.querySelector('.github-form').textContent).not.toMatch(/installation/i);
  });

  it('SP-P-0022 Administrator confirms removal: the edit form offers removal and returns to the project list without the project', async () => {
    vi.mocked(ProjectApi.prototype.getProject).mockResolvedValue({ internalRef: 'project-a', name: 'Alpha', canManage: true, member: true });
    vi.spyOn(ProjectApi.prototype, 'listProjectMembers').mockResolvedValue([]);
    vi.spyOn(AccountApi.prototype, 'listAccounts').mockResolvedValue([]);
    vi.spyOn(GitHubApi.prototype, 'listGitHubApps').mockResolvedValue([]);
    const remove = vi.spyOn(ProjectApi.prototype, 'deleteProject').mockResolvedValue();
    window.history.replaceState({}, '', '/projects/project-a'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    click(fixture, 'Project settings'); await settled(fixture);
    vi.mocked(ProjectApi.prototype.listProjects).mockResolvedValue([{ internalRef: 'project-b', name: 'Beta', canManage: false, member: true }]);
    click(fixture, 'Remove project'); await settled(fixture);
    const dialog = fixture.nativeElement.querySelector('app-project-removal dialog') as HTMLDialogElement;
    ([...dialog.querySelectorAll('button')].find(item => item.textContent?.trim() === 'Remove project') as HTMLButtonElement).click();
    await vi.waitFor(() => { fixture.detectChanges(); expect(fixture.nativeElement.querySelector('#project-form-title')).toBeNull(); });
    await settled(fixture);
    expect(remove).toHaveBeenCalledWith({ ref: 'project-a', idempotencyKey: expect.any(String) });
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Projects');
    expect(fixture.nativeElement.textContent).not.toContain('Alpha');
  });

  it('SP-P-0022 Non-administrator views a project: no removal action is shown', async () => {
    window.history.replaceState({}, '', '/settings/projects'); const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.querySelector('app-project-removal')).toBeNull();
    expect(fixture.nativeElement.textContent).not.toContain('Remove project');
  });

  it('Overview menu returns to the selected project: the product name shows the project list from which it reopens', async () => {
    vi.spyOn(OpenSpecPullRequestApi.prototype, 'listOpenSpecChangePullRequests').mockResolvedValue({ available: false, pullRequests: [] });
    window.history.replaceState({}, '', '/projects/project-a');
    const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    click(fixture, 'Analytics'); await settled(fixture);
    (fixture.nativeElement.querySelector('.nav-footer button') as HTMLButtonElement).click(); fixture.detectChanges(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/');
    click(fixture, 'Open project'); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a');
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Alpha');
    (fixture.nativeElement.querySelector('#tab-nav-changes') as HTMLButtonElement).click(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a/changes');
    (fixture.nativeElement.querySelector('#tab-nav-specs') as HTMLButtonElement).click(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a');
  });

  it('All projects clears the selected project: the project list stays until another is opened', async () => {
    vi.spyOn(ProjectApi.prototype, 'listProjects').mockResolvedValue([{ internalRef: 'project-a', name: 'Alpha', canManage: false, member: true }, { internalRef: 'project-b', name: 'Beta', canManage: false, member: true }]);
    window.history.replaceState({}, '', '/projects/project-a');
    const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    (fixture.nativeElement.querySelector('.nav-footer button') as HTMLButtonElement).click(); fixture.detectChanges(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/');
    expect(fixture.nativeElement.textContent).toContain('Open project');
  });

  it.each([['changes', 'Changes'], ['archive', 'Archive']])('Restore project list navigation: restores a bookmarked project %s view and navigates back to its overview', async (section, title) => {
    window.history.replaceState({}, '', `/projects/project-a/${section}`);
    const fixture = TestBed.createComponent(WorkspacePage); await settled(fixture);
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe(title);
    expect(window.location.pathname).toBe(`/projects/project-a/${section}`);
    expect(fixture.nativeElement.querySelector('.po-nav-switch [aria-selected="true"]')?.textContent).toContain('Changes');
    (fixture.nativeElement.querySelector('#tab-nav-specs') as HTMLButtonElement).click(); fixture.detectChanges(); await settled(fixture);
    expect(window.location.pathname).toBe('/projects/project-a');
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe('Alpha');
    window.history.replaceState({}, '', `/projects/project-a/${section}`); window.dispatchEvent(new PopStateEvent('popstate')); await settled(fixture);
    expect(fixture.nativeElement.querySelector('h1').textContent).toBe(title);
  });

});
