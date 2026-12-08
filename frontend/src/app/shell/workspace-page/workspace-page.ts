import { Component, computed, ElementRef, HostListener, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { NgTemplateOutlet } from '@angular/common';
import { ProjectOverview } from '@features/project-overview/project-overview';
import { AnalyticsPage } from '@features/analytics/analytics-page';
import { MyReviewsPage } from '@features/my-reviews/my-reviews-page';
import { AuthenticationService } from '@core/auth/authentication';
import { Alert } from '@shared/ui/alert/alert';
import { DsButton } from '@shared/ui/button/button';
import { DsInput } from '@shared/ui/text-field/text-field';
import type { MenuGroup, MenuItem } from '@shared/ui/left-menu/left-menu';
import { Panel } from '@shared/ui/panel/panel';
import { Tabs, type Tab } from '@shared/ui/tabs/tabs';
import { ProjectMembers } from '@features/project-overview/project-members';
import { ProjectRemoval } from '@features/project-overview/project-removal';
import { Avatars } from '@shared/ui/avatars/avatars';
import { AccountApi, Configuration, GitHubApi, OpenSpecApi, ProjectApi, ResponseError, type AccountDto, type CreateAccountRequestRolesEnum, type GitHubConnectionDto, type ProjectDto, type UpdateAccountRequestRolesEnum } from '@core/api/generated';
import { DataCollection, type DataColumn, type DataRow } from '@shared/ui/data-collection/data-collection';
import { Loading } from '@shared/ui/spinner/loading';

const NAV_COLLAPSED_KEY = 'specmorrow.navCollapsed';

function readNavCollapsed(): boolean {
  try { return localStorage.getItem(NAV_COLLAPSED_KEY) === 'true'; } catch { return false; }
}

@Component({
  selector: 'app-workspace-page',
  standalone: true,
  imports: [NgTemplateOutlet, DsButton, DsInput, Panel, Avatars, DataCollection, ProjectOverview, ProjectMembers, ProjectRemoval, AnalyticsPage, MyReviewsPage, Tabs, Alert, Loading],
  templateUrl: './workspace-page.html',
  styleUrls: ['./workspace-page.css', './workspace-frame.css'],
})
export class WorkspacePage implements OnInit, OnDestroy {
  protected readonly overviewRef = signal<string | null>(null);
  protected readonly projectSection = signal<'overview' | 'changes' | 'archive'>('overview');
  protected readonly specDetail = signal(false);
  /** The last opened project; its navigator stays beside My reviews, Analytics and Settings. */
  private readonly lastProject = signal<string | null>(null);
  protected readonly projectShell = computed(() => this.overviewRef() ?? (['reviews', 'analytics', 'settings'].includes(this.activeId()) ? this.lastProject() : null));
  protected readonly navOpen = signal(false);
  /** The member's choice to show the navigator as an icon rail; remembered per browser. */
  protected readonly navCollapsed = signal(readNavCollapsed());
  /** Below 1101px the navigator is a sheet, so the rail does not apply. */
  private readonly wideQuery = globalThis.matchMedia?.('(min-width: 1101px)');
  protected readonly wide = signal(this.wideQuery?.matches ?? true);
  private readonly onWideChange = (event: MediaQueryListEvent) => this.wide.set(event.matches);
  protected readonly navRail = computed(() => this.navCollapsed() && this.wide());
  protected readonly userMenu = signal(false);
  private readonly host = inject<ElementRef<HTMLElement>>(ElementRef);
  protected readonly auth = inject(AuthenticationService);
  protected readonly groups = computed<readonly MenuGroup[]>(() => [
    { label: 'Project', items: [
      { id: 'overview', label: 'Overview', icon: 'home' },
      { id: 'changes', label: 'Changes', icon: 'changes' },
      { id: 'archive', label: 'Archive', icon: 'archive' },
    ] },
    { label: 'Workspace', items: [
      { id: 'reviews', label: 'My reviews', icon: 'reviews' },
      { id: 'analytics', label: 'Analytics', icon: 'analytics' },
      { id: 'settings', label: 'Settings', icon: 'settings' },
    ] },
  ]);
  protected readonly activeId = signal('overview');
  protected readonly settingsTab = signal<'profile' | 'projects' | 'accounts'>('profile');
  protected readonly activeLabel = computed(() => this.groups().flatMap(group => group.items).find(item => item.id === this.activeId())?.label ?? 'Overview');
  protected readonly projects = signal<ProjectDto[]>([]);
  protected readonly projectColumns: readonly DataColumn[] = [
    { key: 'name', label: 'Project', width: '40%' },
    { key: 'open', label: 'Overview', action: true, width: '20%' },
    { key: 'access', label: 'Access', width: '20%' },
    { key: 'action', label: 'Action', action: true, width: '20%' },
  ];
  protected readonly projectRows = computed<DataRow[]>(() => this.projects().map(project => ({
    id: project.internalRef,
    cells: {
      name: project.name,
      open: 'Open project',
      access: project.canManage ? 'Can manage' : 'View only',
      action: project.canManage ? 'Edit' : null,
    },
  })));
  protected readonly projectsState = signal<'idle' | 'loading' | 'ready' | 'error'>('idle');
  protected readonly projectError = signal('');
  protected readonly projectFormMode = signal<'create' | 'edit' | null>(null);
  protected readonly editingProject = signal<ProjectDto | null>(null);
  protected readonly creatingProject = signal(false);
  protected readonly projectName = signal('');
  protected readonly projectNameError = signal('');
  protected readonly githubConnection = signal<GitHubConnectionDto | null>(null);
  protected readonly githubEditing = signal(false);
  protected readonly githubApps = signal<string[]>([]);
  protected readonly githubAppId = signal('');
  protected readonly githubOwner = signal('');
  protected readonly githubRepository = signal('');
  protected readonly githubSaving = signal(false);
  protected readonly githubError = signal('');
  protected readonly githubNotice = signal('');
  protected readonly accounts = signal<AccountDto[]>([]);
  protected readonly accountState = signal<'idle' | 'loading' | 'ready' | 'error'>('idle');
  protected readonly accountFormMode = signal<'create' | 'edit' | null>(null);
  protected readonly editingAccount = signal<AccountDto | null>(null);
  protected readonly accountError = signal('');
  protected readonly accountSaving = signal(false);
  protected readonly accountName = signal('');
  protected readonly accountEmail = signal('');
  protected readonly accountFirstName = signal('');
  protected readonly accountLastName = signal('');
  protected readonly accountPassword = signal('');
  protected readonly accountRoles = signal<string[]>(['USER']);
  protected readonly roleSearch = signal('');
  protected readonly roleOptions = [
    { value: 'REVIEWER', label: 'Reviewer' },
    { value: 'EXTERNAL_REVIEWER', label: 'External Reviewer' },
    { value: 'ADMIN', label: 'Admin' },
  ];
  protected readonly visibleRoleOptions = computed(() => {
    const query = this.roleSearch().trim().toLowerCase();
    return this.roleOptions.filter(role => `${role.label} ${role.value.replaceAll('_', ' ')}`.toLowerCase().includes(query));
  });
  protected readonly accountEnabled = signal(true);
  protected readonly profileAccount = signal<AccountDto | null>(null);
  protected readonly profileState = signal<'idle' | 'loading' | 'ready' | 'error'>('idle');
  protected readonly profileError = signal('');
  protected readonly profileSaving = signal(false);
  protected readonly profileSaved = signal(false);
  protected readonly profilePasswordError = signal('');
  protected readonly profilePasswordSaving = signal(false);
  protected readonly profilePasswordSaved = signal(false);
  protected readonly accountColumns: readonly DataColumn[] = [
    { key: 'username', label: 'Username', width: '20%' }, { key: 'name', label: 'Name', width: '20%', appearance: 'person' },
    { key: 'email', label: 'Email', width: '25%' }, { key: 'roles', label: 'Roles', width: '20%' },
    { key: 'status', label: 'Status', width: '8%' }, { key: 'action', label: 'Action', action: true, width: '7%' },
  ];
  protected readonly accountRows = computed<DataRow[]>(() => this.accounts().map(account => ({
    id: account.accountId, cells: { username: account.username, name: `${account.firstName} ${account.lastName}`, email: account.email,
      roles: account.roles.join(', '), status: account.enabled ? 'Active' : 'Disabled', action: account.enabled && this.isCurrentAccount(account) ? null : account.enabled ? 'Disable' : 'Enable' },
  })));
  protected readonly userName = computed(() => this.auth.user()?.profile?.name || this.auth.user()?.profile?.preferred_username || '');
  protected readonly isAdmin = computed(() => {
    const realmAccess = this.auth.user()?.profile['realm_access'];
    if (typeof realmAccess !== 'object' || realmAccess === null || !('roles' in realmAccess)) return false;
    const roles = realmAccess.roles;
    return Array.isArray(roles) && roles.includes('ADMIN');
  });
  protected readonly settingsTabs = computed<Tab[]>(() => [
    { id: 'profile', label: 'My profile' },
    { id: 'projects', label: 'Projects' },
    ...(this.isAdmin() ? [{ id: 'accounts', label: 'Accounts' }] : []),
  ]);
  protected isCurrentAccount(account: AccountDto | null | undefined): boolean {
    return account?.accountId === this.auth.user()?.profile['sub'];
  }
  private readonly projectApi = new ProjectApi(new Configuration({
    basePath: window.location.origin,
    accessToken: () => this.auth.user()?.access_token ?? '',
  }));
  private readonly openSpecApi = new OpenSpecApi(new Configuration({
    basePath: window.location.origin,
    accessToken: () => this.auth.user()?.access_token ?? '',
  }));
  private readonly githubApi = new GitHubApi(new Configuration({
    basePath: window.location.origin,
    accessToken: () => this.auth.user()?.access_token ?? '',
  }));
  private readonly accountApi = new AccountApi(new Configuration({
    basePath: window.location.origin,
    accessToken: () => this.auth.user()?.access_token ?? '',
  }));

  constructor() {
    this.wideQuery?.addEventListener('change', this.onWideChange);
    this.restoreNavigation();
    window.addEventListener('popstate', this.restoreNavigation);
  }

  ngOnInit(): void {
    if (this.projectsState() === 'idle') void this.loadProjects();
  }

  private readonly restoreNavigation = (): void => {
    this.resetNavigationForms();
    const params = new URLSearchParams(window.location.search);
    const pathname = window.location.pathname.replace(/\/$/, '') || '/';
    const legacyView = params.get('view');
    const legacyTab = params.get('tab');
    const sections: Record<string, string> = {
      '/': 'overview', '/overview': 'overview', '/changes': 'changes',
      '/archive': 'archive', '/reviews': 'reviews', '/analytics': 'analytics',
    };
    const projectRoute = /^\/projects\/([^/]+)(?:\/(changes|archive))?$/.exec(pathname);
    this.projectSection.set(projectRoute?.[2] === 'changes' || projectRoute?.[2] === 'archive' ? projectRoute[2] : 'overview');
    this.overviewRef.set(projectRoute?.[1] ?? null);
    if (projectRoute) { this.lastProject.set(projectRoute[1]); }
    this.navOpen.set(false); this.userMenu.set(false);
    let view = projectRoute ? this.projectSection() : sections[pathname] ?? 'overview';
    let tab: 'profile' | 'projects' | 'accounts' = 'profile';
    let route = projectRoute || sections[pathname] ? pathname : '/';
    if (pathname === '/' && legacyView === 'settings') {
      view = 'settings';
      tab = legacyTab === 'projects' || legacyTab === 'accounts' ? legacyTab : 'profile';
      route = `/settings/${tab}`;
    } else if (pathname === '/settings' || pathname.startsWith('/settings/')) {
      view = 'settings';
      const requestedTab = pathname.split('/')[2];
      tab = requestedTab === 'projects' || requestedTab === 'accounts' ? requestedTab : 'profile';
      route = `/settings/${tab}`;
    }
    if (tab === 'accounts' && !this.isAdmin()) {
      tab = 'profile';
      route = '/settings/profile';
    }
    this.activeId.set(view);
    this.settingsTab.set(tab);
    params.delete('view'); params.delete('tab');
    const query = params.size ? `?${params}` : '';
    if (window.location.pathname !== route || legacyView || legacyTab) {
      window.history.replaceState(window.history.state, '', `${route}${query}${window.location.hash}`);
    }
    if (view === 'overview' && !projectRoute) { this.lastProject.set(null); void this.loadProjects(); }
    if (view === 'settings' && this.settingsTab() === 'profile') void this.loadMyAccount();
    if (view === 'settings' && this.settingsTab() === 'accounts' && this.isAdmin()) void this.loadAccounts();
    if (view === 'settings' && this.settingsTab() === 'projects') void this.loadProjects();
  };

  private updateNavigationUrl(): void {
    const url = new URL(window.location.href);
    url.searchParams.delete('view'); url.searchParams.delete('tab');
    const path = this.activeId() === 'settings' ? `/settings/${this.settingsTab()}` : this.activeId() === 'overview' ? '/' : `/${this.activeId()}`;
    window.history.pushState(window.history.state, '', `${path}${url.search}${url.hash}`);
  }

  protected select(item: Pick<MenuItem, 'id' | 'label'>): void {
    this.navOpen.set(false);
    if ((item.id === 'overview' || item.id === 'changes' || item.id === 'archive') && this.lastProject()) {
      this.openProject(this.lastProject()!, item.id);
      return;
    }
    this.resetNavigationForms();
    this.overviewRef.set(null);
    this.activeId.set(item.id);
    if (item.id === 'overview') void this.loadProjects();
    if (item.id === 'settings') {
      this.settingsTab.set('profile');
      void this.loadMyAccount();
    }
    this.updateNavigationUrl();
  }

  protected selectSettingsTab(tab: 'profile' | 'projects' | 'accounts'): void {
    this.resetNavigationForms();
    this.settingsTab.set(tab);
    this.updateNavigationUrl();
    if (tab === 'profile') void this.loadMyAccount();
    if (tab === 'accounts' && this.isAdmin()) void this.loadAccounts();
    if (tab === 'projects') void this.loadProjects();
  }

  private resetNavigationForms(): void {
    this.projectFormMode.set(null);
    this.editingProject.set(null);
    this.githubEditing.set(false);
    this.accountFormMode.set(null);
    this.editingAccount.set(null);
  }

  protected async loadMyAccount(): Promise<void> {
    this.profileState.set('loading'); this.profileError.set(''); this.profileSaved.set(false); this.profilePasswordError.set(''); this.profilePasswordSaved.set(false);
    try {
      const account = await this.accountApi.getMyAccount();
      this.profileAccount.set(account); this.accountEmail.set(account.email);
      this.accountFirstName.set(account.firstName); this.accountLastName.set(account.lastName);
      this.accountPassword.set(''); this.profileState.set('ready');
    } catch {
      this.profileState.set('error'); this.profileError.set('Your profile could not be loaded. Check your connection and try again.');
    }
  }

  protected async saveMyAccount(event: SubmitEvent): Promise<void> {
    event.preventDefault(); this.profileSaving.set(true); this.profileError.set(''); this.profileSaved.set(false);
    try {
      const account = await this.accountApi.updateMyAccount({ updateOwnProfileRequest: {
        email: this.accountEmail(), firstName: this.accountFirstName(), lastName: this.accountLastName(),
      } });
      this.profileAccount.set(account);
      this.profileSaved.set(true);
    } catch (error) {
      this.profileError.set(error instanceof ResponseError && error.response.status === 400
        ? 'The server rejected these profile details. Check that your email address is valid.'
        : 'Your profile could not be saved. Check your connection and try again.');
    } finally { this.profileSaving.set(false); }
  }

  protected async saveMyPassword(event: SubmitEvent): Promise<void> {
    event.preventDefault(); this.profilePasswordError.set(''); this.profilePasswordSaved.set(false);
    const account = this.profileAccount();
    if (!account) return;
    this.profilePasswordSaving.set(true);
    try {
      await this.accountApi.updateMyAccount({ updateOwnProfileRequest: {
        email: account.email, firstName: account.firstName, lastName: account.lastName, password: this.accountPassword(),
      } });
      this.accountPassword.set('');
      this.profilePasswordSaved.set(true);
    } catch (error) {
      this.profilePasswordError.set(error instanceof ResponseError && error.response.status === 400
        ? 'The password was rejected. Use at least 8 characters and meet your workspace password rules.'
        : 'Your password could not be changed. Check your connection and try again.');
    } finally { this.profilePasswordSaving.set(false); }
  }

  protected async loadAccounts(): Promise<void> {
    this.accountState.set('loading'); this.accountError.set('');
    try { this.accounts.set(await this.accountApi.listAccounts()); this.accountState.set('ready'); }
    catch { this.accountState.set('error'); this.accountError.set('Accounts could not be loaded. Check your connection and try again.'); }
  }

  protected openAccountForm(account?: AccountDto): void {
    this.accountError.set(''); this.editingAccount.set(account ?? null);
    this.accountName.set(account?.username ?? ''); this.accountEmail.set(account?.email ?? '');
    this.accountFirstName.set(account?.firstName ?? ''); this.accountLastName.set(account?.lastName ?? ''); this.roleSearch.set('');
    this.accountPassword.set(''); this.accountRoles.set(account?.roles ?? ['USER']); this.accountEnabled.set(account?.enabled ?? true);
    this.accountFormMode.set(account ? 'edit' : 'create');
  }

  protected async saveAccount(event: SubmitEvent): Promise<void> {
    event.preventDefault(); if (!this.isAdmin()) return;
    this.accountSaving.set(true); this.accountError.set('');
    const editing = this.editingAccount();
    try {
      if (editing) {
        const updated = await this.accountApi.updateAccount({ updateAccountRequest: {
          accountId: editing.accountId, email: this.accountEmail(), firstName: this.accountFirstName(), lastName: this.accountLastName(),
          roles: new Set(this.accountRoles() as UpdateAccountRequestRolesEnum[]), enabled: this.isCurrentAccount(editing) ? true : this.accountEnabled(), ...(this.accountPassword() ? { password: this.accountPassword() } : {}),
        } });
        this.accounts.update(rows => rows.map(row => row.accountId === updated.accountId ? updated : row));
      } else {
        const created = await this.accountApi.createAccount({ createAccountRequest: {
          username: this.accountName(), email: this.accountEmail(), firstName: this.accountFirstName(), lastName: this.accountLastName(),
          password: this.accountPassword(), roles: new Set(this.accountRoles() as CreateAccountRequestRolesEnum[]),
        } }); this.accounts.update(rows => [...rows, created]);
      }
      this.accountFormMode.set(null); this.editingAccount.set(null);
    } catch { this.accountError.set('Account could not be saved. Check the details and try again.'); }
    finally { this.accountSaving.set(false); }
  }

  protected async toggleAccount(account: AccountDto): Promise<void> {
    if (!this.isAdmin() || (account.enabled && this.isCurrentAccount(account))) return;
    try {
      const updated = await this.accountApi.updateAccount({ updateAccountRequest: {
        accountId: account.accountId, email: account.email, firstName: account.firstName, lastName: account.lastName, roles: new Set(account.roles), enabled: !account.enabled,
      } });
      this.accounts.update(rows => rows.map(row => row.accountId === updated.accountId ? updated : row));
    } catch { this.accountError.set('Account access could not be changed. Please try again.'); }
  }

  protected toggleRole(role: string, checked: boolean): void {
    this.accountRoles.update(roles => checked ? [...new Set([...roles, role])] : roles.filter(item => item !== role));
  }

  protected selectAccountAction(event: { row: DataRow; column: DataColumn }): void {
    const account = this.accounts().find(item => item.accountId === event.row.id);
    if (!account) return;
    if (event.column.key === 'action') void this.toggleAccount(account); else this.openAccountForm(account);
  }

  protected async loadProjects(): Promise<void> {
    this.projectsState.set('loading');
    this.projectError.set('');
    try {
      const projects = await this.projectApi.listProjects();
      this.projects.set(projects);
      // A sole project is the implicit selection, so the Overview/Changes/Archive menu items open it.
      if (projects.length === 1 && !this.lastProject()) this.lastProject.set(projects[0].internalRef);
      this.projectsState.set('ready');
      if (projects.length === 1 && this.activeId() === 'overview' && !this.overviewRef()) {
        this.openProject(projects[0].internalRef, 'overview', true);
      }
    } catch {
      this.projectsState.set('error');
      this.projectError.set('Projects could not be loaded. Check your connection and try again.');
    }
  }

  protected async createProject(event: SubmitEvent): Promise<void> {
    event.preventDefault();
    const name = this.projectName().trim();
    if (!name) {
      this.projectNameError.set('Enter a project name.');
      return;
    }
    const editing = this.editingProject();
    if (!editing && !this.isAdmin()) return;
    this.creatingProject.set(true);
    this.projectError.set('');
    try {
      if (editing) {
        const project = await this.projectApi.updateProject({ ref: editing.internalRef, updateProjectRequest: { name } });
        this.projects.update(projects => projects.map(item => item.internalRef === project.internalRef ? project : item));
      } else {
        const project = await this.projectApi.createProject({ createProjectRequest: { name } });
        this.projects.update(projects => [...projects, project]);
      }
      this.projectName.set('');
      this.projectNameError.set('');
      this.editingProject.set(null);
      this.projectFormMode.set(null);
    } catch {
      this.projectError.set(editing ? 'Project could not be updated. Check your access and try again.' : 'Project could not be created. Please try again.');
    } finally {
      this.creatingProject.set(false);
    }
  }

  protected openCreateForm(): void {
    this.projectError.set('');
    this.editingProject.set(null);
    this.projectName.set('');
    this.projectNameError.set('');
    this.projectFormMode.set('create');
  }

  protected openEditForm(project: ProjectDto): void {
    this.projectError.set('');
    this.editingProject.set(project);
    this.projectName.set(project.name);
    this.projectNameError.set('');
    this.projectFormMode.set('edit');
    void this.loadGitHubConnection(project.internalRef);
  }

  protected async loadGitHubConnection(ref: string): Promise<void> {
    this.githubError.set('');
    this.githubNotice.set('');
    try {
      const connection = await this.githubApi.getGitHubConnection({ ref });
      this.githubConnection.set(connection);
      this.githubEditing.set(false);
      const apps = await this.githubApi.listGitHubApps({ ref });
      this.githubApps.set(apps);
      const connectedAppId = connection.appId;
      this.githubAppId.set(connectedAppId && apps.includes(connectedAppId) ? connectedAppId : apps[0] ?? '');
      this.githubOwner.set(connection.owner ?? '');
      this.githubRepository.set(connection.repository ?? '');
    } catch {
      this.githubError.set('GitHub connection status could not be loaded. Try again.');
    }
  }

  protected async connectGitHub(): Promise<void> {
    const project = this.editingProject();
    if (!project) return;
    if (!this.githubApps().includes(this.githubAppId()) || !this.githubOwner().trim() || !this.githubRepository().trim()) {
      this.githubError.set('Select a configured GitHub App and enter the repository owner and name.');
      return;
    }
    this.githubSaving.set(true);
    this.githubError.set('');
    this.githubNotice.set('');
    try {
      const connection = await this.githubApi.connectGitHubRepository({
        ref: project.internalRef,
        idempotencyKey: crypto.randomUUID(),
        gitHubConnectionRequest: {
          appId: this.githubAppId(),
          owner: this.githubOwner().trim(),
          repository: this.githubRepository().trim(),
        },
      });
      this.githubConnection.set(connection);
      this.githubEditing.set(false);
      this.githubNotice.set(connection.syncStatus === 'ERROR'
        ? 'Repository connected, but the initial OpenSpec sync failed. Check the status and retry.'
        : 'Repository connected and OpenSpec content synchronized.');
    } catch {
      this.githubError.set('Repository could not be connected. Check the App, installation, repository name, and access.');
    } finally {
      this.githubSaving.set(false);
    }
  }

  protected async disconnectGitHub(): Promise<void> {
    const project = this.editingProject();
    if (!project) return;
    this.githubSaving.set(true);
    this.githubError.set('');
    try {
      await this.githubApi.disconnectGitHubRepository({
        ref: project.internalRef,
        idempotencyKey: crypto.randomUUID(),
      });
      this.githubConnection.set({ connected: false });
      this.githubEditing.set(false);
      this.githubNotice.set('Repository disconnected. Saved snapshots remain available.');
    } catch {
      this.githubError.set('Repository could not be disconnected. Try again.');
    } finally {
      this.githubSaving.set(false);
    }
  }

  protected async refreshOpenSpec(): Promise<void> {
    const project = this.editingProject();
    if (!project) return;
    this.githubSaving.set(true);
    this.githubError.set('');
    this.githubNotice.set('');
    try {
      const snapshot = await this.openSpecApi.syncOpenSpecSnapshot({
        ref: project.internalRef,
        idempotencyKey: crypto.randomUUID(),
      });
      this.githubNotice.set(`OpenSpec synced from ${snapshot.sourceCommitSha.slice(0, 12)} at ${new Date(snapshot.syncedAt).toLocaleString()}.`);
      await this.loadGitHubConnection(project.internalRef);
    } catch {
      this.githubError.set('OpenSpec synchronization failed. The last successful snapshot is still available. Try again.');
    } finally {
      this.githubSaving.set(false);
    }
  }

  protected selectProjectAction(event: { row: DataRow; column: DataColumn }): void {
    const project = this.projects().find(item => item.internalRef === event.row.id);
    if (event.column.key === 'open') this.openProject(event.row.id);
    else if (project?.canManage) this.showProjectSettings(project);
  }

  /** Opens an in-workspace URL, such as a mention's discussion, as if it had been loaded. */
  protected openLink(url: string): void {
    this.specDetail.set(false);
    window.history.pushState({}, '', url);
    this.restoreNavigation();
  }

  protected openProject(ref: string, section: 'overview' | 'changes' | 'archive' = 'overview', replace = false): void {
    this.specDetail.set(false);
    this.lastProject.set(ref); this.navOpen.set(false);
    this.resetNavigationForms(); this.activeId.set(section); this.projectSection.set(section); this.overviewRef.set(ref);
    window.history[replace ? 'replaceState' : 'pushState']({}, '', `/projects/${encodeURIComponent(ref)}${section === 'overview' ? '' : '/' + section}`);
  }

  protected showProjectSettings(project: ProjectDto): void {
    if (!project.canManage) return;
    this.specDetail.set(false);
    this.overviewRef.set(null); this.activeId.set('settings'); this.settingsTab.set('projects');
    this.updateNavigationUrl(); this.openEditForm(project);
  }

  protected createFromOverview(): void {
    this.activeId.set('settings'); this.settingsTab.set('projects');
    this.updateNavigationUrl(); this.openCreateForm();
  }

  protected returnToOverview(): void { this.lastProject.set(null); this.select({ id: 'overview', label: 'Overview' }); }

  /** The logo collapses or expands the navigator, or opens and closes the sheet on narrow screens. */
  protected toggleNav(): void {
    if (!this.wide()) { this.navOpen.set(!this.navOpen()); return; }
    const collapsed = !this.navCollapsed();
    this.navCollapsed.set(collapsed);
    try { localStorage.setItem(NAV_COLLAPSED_KEY, String(collapsed)); } catch { /* storage unavailable: keep the choice for this visit */ }
  }

  protected openProfile(): void { this.select({ id: 'settings', label: 'Settings' }); }

  protected closeUserMenu(focus = false): void {
    this.userMenu.set(false);
    if (focus) this.host.nativeElement.querySelector<HTMLElement>('.user-button')?.focus();
  }

  @HostListener('document:click', ['$event'])
  protected closeMenuOutside(event: MouseEvent): void {
    if (this.userMenu() && !(event.target as HTMLElement).closest?.('.topbar-user')) this.userMenu.set(false);
  }

  ngOnDestroy(): void { window.removeEventListener('popstate', this.restoreNavigation); this.wideQuery?.removeEventListener('change', this.onWideChange); }


  protected projectRemoved(ref: string): void {
    if (this.lastProject() === ref) this.lastProject.set(null);
    this.closeProjectForm();
    void this.loadProjects();
  }

  protected closeProjectForm(): void {
    this.projectFormMode.set(null);
    this.editingProject.set(null);
    this.projectName.set('');
    this.projectNameError.set('');
  }
}
