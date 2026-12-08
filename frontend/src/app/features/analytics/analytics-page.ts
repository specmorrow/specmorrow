import { Component, computed, inject, OnDestroy, OnInit, signal } from '@angular/core';
import { AuthenticationService } from '@core/auth/authentication';
import { Alert } from '@shared/ui/alert/alert';
import { DsButton } from '@shared/ui/button/button';
import { DsInput } from '@shared/ui/text-field/text-field';
import { Panel } from '@shared/ui/panel/panel';
import { Loading } from '@shared/ui/spinner/loading';
import { Skeleton } from '@shared/ui/skeleton/skeleton';
import { snapshotSummary } from '@core/openspec/snapshot-summary';
import { Configuration, GitHubApi, OpenSpecApi, OpenSpecPullRequestApi, ProjectApi, ResponseError, ReviewApi, type ProjectDto } from '@core/api/generated';
import { outcomeTotals, requirementInstances, reviewerRows, type ReviewSource } from './analytics-aggregation';

/** Saved-source provenance used for retained/stale warnings (SP-RV-0011). */
export interface SourceNote {
  readonly key: string;
  readonly project: string;
  readonly label: string;
  readonly detail: string;
  readonly warning?: string;
}

/** Baseline spec sources feed the figures; change sources are the open-changes queue (SP-RV-0012). */
interface ProjectLoad { readonly specs: ReviewSource[]; readonly changes: ReviewSource[]; readonly notes: SourceNote[] }

type Failure = { readonly kind: 'source'; readonly project: ProjectDto } | { readonly kind: 'access'; readonly project: ProjectDto } | { readonly kind: 'session' };

/** Bounded concurrency shared by every saved read of one load (design decision 6). */
function limiter(size: number) {
  let active = 0;
  const waiting: (() => void)[] = [];
  return async <T>(task: () => Promise<T>): Promise<T> => {
    while (active >= size) await new Promise<void>(resolve => waiting.push(resolve));
    active++;
    try { return await task(); } finally { active--; waiting.shift()?.(); }
  };
}

const short = (sha: string) => sha.slice(0, 12);
const when = (date: Date | undefined) => date ? date.toLocaleString() : 'unknown time';

@Component({
  selector: 'app-analytics-page',
  standalone: true,
  imports: [DsButton, DsInput, Panel, Alert, Loading, Skeleton],
  templateUrl: './analytics-page.html',
  styleUrl: './analytics-page.css',
})
export class AnalyticsPage implements OnInit, OnDestroy {
  static readonly WORKERS = 4;
  private readonly auth = inject(AuthenticationService);
  private readonly config = new Configuration({ basePath: window.location.origin, accessToken: () => this.auth.user()?.access_token ?? '' });
  private readonly projectApi = new ProjectApi(this.config);
  private readonly openSpecApi = new OpenSpecApi(this.config);
  private readonly prApi = new OpenSpecPullRequestApi(this.config);
  private readonly githubApi = new GitHubApi(this.config);
  private readonly reviewApi = new ReviewApi(this.config);
  private generation = 0;

  protected readonly projects = signal<ProjectDto[]>([]);
  protected readonly projectsState = signal<'loading' | 'ready' | 'error'>('loading');
  /** Empty string is All accessible projects; reload always starts there. */
  protected readonly scope = signal('');
  protected readonly state = signal<'loading' | 'ready' | 'error' | 'session'>('loading');
  protected readonly failedProjects = signal<string[]>([]);
  protected readonly specs = signal<ReviewSource[]>([]);
  protected readonly changes = signal<ReviewSource[]>([]);
  protected readonly notes = signal<SourceNote[]>([]);
  protected readonly totals = computed(() => outcomeTotals(requirementInstances(this.specs())));
  protected readonly openChanges = computed(() => outcomeTotals(requirementInstances(this.changes())));
  protected readonly reviewers = computed(() => reviewerRows(requirementInstances([...this.specs(), ...this.changes()])));
  /** Figures stay unavailable until every selected source has loaded (SP-RV-0014). */
  protected readonly cards = computed(() => {
    const totals = this.totals(), ready = this.state() === 'ready';
    const value = (count: number) => ready ? String(count) : '—';
    return [
      { label: 'Approved', value: value(totals.approved), hint: 'Approved requirements' },
      { label: 'Remaining', value: value(totals.pending), hint: 'No decision yet' },
      { label: 'Need action', value: value(totals.needAction), hint: 'Rejected or changes requested' },
      { label: 'Reviewed', value: value(totals.reviewed), hint: ready ? `${totals.reviewedPercent}% of requirements have a decision` : 'Reviewed percentage unavailable' },
      { label: 'Total requirements', value: value(totals.total), hint: 'In the current baseline' },
    ];
  });
  protected readonly donut = computed(() => {
    const { approved, rejected, changesRequested, total } = this.totals();
    const at = (count: number) => `${(100 * count / Math.max(total, 1)).toFixed(2)}%`;
    const a = approved, r = a + rejected, c = r + changesRequested;
    return `conic-gradient(var(--analytics-approved) 0 ${at(a)}, var(--analytics-rejected) 0 ${at(r)}, var(--analytics-changes) 0 ${at(c)}, var(--analytics-pending) 0 100%)`;
  });
  protected readonly scopeName = computed(() => this.projects().find(project => project.internalRef === this.scope())?.name ?? 'All accessible projects');

  ngOnInit(): void { void this.loadProjects(); }

  ngOnDestroy(): void { this.generation++; }

  protected async loadProjects(): Promise<void> {
    const generation = ++this.generation;
    this.clear(); this.projectsState.set('loading'); this.state.set('loading');
    try {
      const projects = await this.projectApi.listProjects();
      if (generation !== this.generation) return;
      this.projects.set(projects); this.projectsState.set('ready');
      if (this.scope() && !projects.some(project => project.internalRef === this.scope())) this.scope.set('');
      await this.load(generation);
    } catch (error) {
      if (generation !== this.generation) return;
      if (error instanceof ResponseError && error.response.status === 401) { this.state.set('session'); return; }
      this.projectsState.set('error'); this.state.set('error');
    }
  }

  protected selectScope(ref: string): void {
    this.scope.set(ref);
    void this.load(++this.generation);
  }

  protected retry(): void {
    if (this.projectsState() !== 'ready') void this.loadProjects();
    else void this.load(++this.generation);
  }

  protected signIn(): void { void this.auth.signIn(); }

  private clear(): void { this.specs.set([]); this.changes.set([]); this.notes.set([]); this.failedProjects.set([]); }

  private async load(generation: number): Promise<void> {
    this.clear(); this.state.set('loading');
    const selected = this.projects().filter(project => !this.scope() || project.internalRef === this.scope());
    const limit = limiter(AnalyticsPage.WORKERS);
    const results = await Promise.all(selected.map(project => this.loadProject(project, limit).then(
      load => ({ project, load }),
      error => ({ project, failure: this.failure(project, error) }))));
    if (generation !== this.generation) return;
    const failures = results.flatMap(result => 'failure' in result ? [result.failure] : []);
    if (failures.some(failure => failure.kind === 'session')) { this.state.set('session'); return; }
    // An inaccessible project is cleared and the accessible scope reloaded rather than reported as a source failure.
    if (failures.some(failure => failure.kind === 'access')) {
      const lost = new Set(failures.flatMap(failure => failure.kind === 'access' ? [failure.project.internalRef] : []));
      const projects = await this.projectApi.listProjects().catch(() => null);
      if (generation !== this.generation) return;
      if (projects && projects.every(project => !lost.has(project.internalRef))) {
        this.projects.set(projects);
        if (lost.has(this.scope())) this.scope.set('');
        void this.load(++this.generation);
        return;
      }
    }
    if (failures.length) {
      this.failedProjects.set(failures.flatMap(failure => failure.kind === 'session' ? [] : [failure.project.name]));
      this.state.set('error');
      return;
    }
    const loads = results.flatMap(result => 'load' in result ? [result.load] : []);
    this.specs.set(loads.flatMap(load => load.specs));
    this.changes.set(loads.flatMap(load => load.changes));
    this.notes.set(loads.flatMap(load => load.notes));
    this.state.set('ready');
  }

  private failure(project: ProjectDto, error: unknown): Failure {
    const status = error instanceof ResponseError ? error.response.status : 0;
    return status === 401 ? { kind: 'session' } : status === 403 || status === 404 ? { kind: 'access', project } : { kind: 'source', project };
  }

  /** Resolves one project's saved baseline and open-PR sources, then their current review summaries and the baseline spec summaries. Saved reads only. */
  private async loadProject(project: ProjectDto, limit: ReturnType<typeof limiter>): Promise<ProjectLoad> {
    const ref = project.internalRef;
    const [snapshots, collection, connection] = await Promise.all([
      limit(() => this.openSpecApi.listOpenSpecSnapshots({ ref })),
      limit(() => this.prApi.listOpenSpecChangePullRequests({ ref })),
      limit(() => this.githubApi.getGitHubConnection({ ref })),
    ]);
    const baseline = [...snapshots].sort((a, b) => b.syncedAt.getTime() - a.syncedAt.getTime())[0];
    const openPrs = collection.pullRequests.filter(pr => pr.state === 'OPEN').sort((a, b) => a.number - b.number);
    // A change directory in an open PR replaces the baseline copy; separate PRs stay separate.
    const prPaths = new Set(openPrs.flatMap(pr => snapshotSummary(pr.files).active.map(change => change.path)));
    const [specReviews, baselineReviews, ...prReviews] = await Promise.all([
      baseline ? limit(() => this.reviewApi.listBaselineReviews({ ref, commitSha: baseline.sourceCommitSha })) : Promise.resolve([]),
      baseline ? limit(() => this.reviewApi.listChangeReviews({ ref, commitSha: baseline.sourceCommitSha })) : Promise.resolve([]),
      ...openPrs.map(pr => limit(() => this.reviewApi.listChangeReviews({ ref, commitSha: pr.headSha, pullRequest: pr.number, sourceRepository: pr.repositoryId }))),
    ]);
    const specs: ReviewSource[] = baseline ? [{ projectRef: ref, kind: 'baseline', repositoryId: baseline.repositoryId, reviews: specReviews }] : [];
    const changes: ReviewSource[] = [
      ...(baseline ? [{ projectRef: ref, kind: 'baseline' as const, repositoryId: baseline.repositoryId, reviews: baselineReviews.filter(review => !prPaths.has(review.changePath)) }] : []),
      ...openPrs.map((pr, index) => ({ projectRef: ref, kind: 'pr' as const, repositoryId: pr.repositoryId, pullRequest: pr.number, reviews: prReviews[index] })),
    ];
    const retained = baseline && !connection.connected ? 'Repository disconnected; showing the retained saved snapshot.' : undefined;
    const stale = collection.error ? `PR discovery last failed (${collection.error}); showing PR changes saved ${when(collection.lastSuccessfulAt)}.` : undefined;
    const notes: SourceNote[] = [
      baseline
        ? { key: `${ref}:baseline`, project: project.name, label: 'Baseline', detail: `Commit ${short(baseline.sourceCommitSha)} · saved ${when(baseline.syncedAt)}`, warning: retained }
        : { key: `${ref}:baseline`, project: project.name, label: 'Baseline', detail: 'No OpenSpec snapshot has been imported.' },
      ...openPrs.map(pr => ({ key: `${ref}:pr:${pr.repositoryId}:${pr.number}`, project: project.name, label: `PR #${pr.number} ${pr.title}`,
        detail: `Head ${short(pr.headSha)} · discovered ${when(collection.lastSuccessfulAt)}`, warning: stale })),
      ...(!openPrs.length && stale ? [{ key: `${ref}:prs`, project: project.name, label: 'Pull requests', detail: 'No saved open PR changes.', warning: stale }] : []),
    ];
    return { specs, changes, notes };
  }
}
