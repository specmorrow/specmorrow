import { Component, computed, effect, ElementRef, inject, input, OnDestroy, output, signal, untracked, viewChild } from '@angular/core';
import { DatePipe, NgTemplateOutlet } from '@angular/common';
import { CommentApi, Configuration, OpenSpecPullRequestApi, type ChangeRequestThreadDto, type ChangeRequesterDto, type MentionRecipientDto, type MentionRequest, type UpdateChangeRequestThreadStatusRequestStatusEnum, type ChangePullRequestCollectionDto, type ChangePullRequestDto, type OpenSpecPriorSpecDto, GitHubApi, OpenSpecApi, ProjectApi, ReviewApi, ResponseError, type ChangeReviewSummaryDto, type PullRequestApprovalDtoStatusEnum, type RequirementReviewDto, type RecordRequirementDecisionRequestDecisionEnum, type DecisionEventDto, type RequirementVersionDto, type GitHubConnectionDto, type OpenSpecSnapshotDto, type OpenSpecSnapshotFileDto, type ProjectDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { Alert } from '@shared/ui/alert/alert';
import { DsButton } from '@shared/ui/button/button';
import { DsInput } from '@shared/ui/text-field/text-field';
import { VersionsPanel, type ArchivedVersion } from '@shared/ui/versions-panel/versions-panel';
import { Panel } from '@shared/ui/panel/panel';
import { Stat, Stats } from '@shared/ui/stat/stat';
import { Avatars } from '@shared/ui/avatars/avatars';
import { groupBaseline, headingCounts, snapshotSummary } from '@core/openspec/snapshot-summary';
import { MentionDirectory } from './mention-directory';
import { MemberPicker } from './member-picker';
import { specDocument } from './spec-markdown';
import { ChangeComparison } from './change-comparison';
import type { ActivityState } from './requirement-decision-panel';
import { RequirementPage, type RequirementChange, type RequirementSelection } from './requirement-page';
import { deltaRequirements } from './spec-diff';
import { SegmentedControl } from '@shared/ui/segmented-control/segmented-control';
import { Badge } from '@shared/ui/badge/badge';
import { DecisionBar } from '@shared/ui/decision-bar/decision-bar';
import { Tabs, type Tab } from '@shared/ui/tabs/tabs';
import { Icon } from '@shared/ui/icon/icon';
import { Loading } from '@shared/ui/spinner/loading';
import { Skeleton } from '@shared/ui/skeleton/skeleton';
import { reviewRollup, rollupLabels, rollupTones, sumCounts, type ReviewCounts } from './review-rollup';

function capabilityCounts(changes: readonly { files: readonly OpenSpecSnapshotFileDto[] }[]): ReadonlyMap<string, number> {
  const counts = new Map<string, number>();
  for (const change of changes) {
    const capabilities = new Set(change.files.flatMap(file => /\/specs\/(.+)\/spec\.md$/.exec(file.path)?.[1] ?? []));
    capabilities.forEach(capability => counts.set(capability, (counts.get(capability) ?? 0) + 1));
  }
  return counts;
}
/** A change folder's name without the date an archive adds, so a change keeps its requester when archived. */
const changeName = (name: string) => name.replace(/^\d{4}-\d{2}-\d{2}-/, '');
const deltaSpecPath = /^(?:changes\/archive|archive|changes)\/[^/]+\/specs\/.+\/spec\.md$/;
const approvalKey = (pr: ChangePullRequestDto) => `${pr.repositoryId}:${pr.number}:${pr.headSha}`;
/** The rule of SP-RV-0057: some change of the PR has requirements and every requirement of every change is approved. */
function prFullyApproved(reviews: readonly ChangeReviewSummaryDto[], pr: ChangePullRequestDto): boolean {
  const prefix = `pr:${pr.repositoryId}:${pr.number}:`;
  const changes = reviews.filter(review => review.changePath.startsWith(prefix));
  return changes.some(change => change.requirements.length > 0) && changes.every(change => change.requirements.every(requirement => requirement.decision === 'APPROVED'));
}
const approvalLabels: Record<Exclude<PullRequestApprovalDtoStatusEnum, 'NONE'>, string> = {
  SUBMITTED: 'Approved on GitHub',
  SKIPPED: 'Not sent to GitHub: the pull request was closed, merged or changed',
  REFUSED: 'GitHub refused the approval',
};

/** The server's RFC 9457 reason for a failed call: its `errors` when it lists any, else its `detail`. */
async function serverDetail(error: unknown): Promise<string> {
  if (!(error instanceof ResponseError)) return '';
  try { const body = await error.response.clone().json(); const errors = Array.isArray(body?.errors) ? body.errors.filter((item: unknown) => typeof item === 'string') : [];
    return errors.length ? errors.join('; ') : typeof body?.detail === 'string' ? body.detail : ''; } catch { return ''; }
}

@Component({
  selector: 'app-project-overview',
  standalone: true,
  imports: [DatePipe, NgTemplateOutlet, DsButton, Panel, Avatars, VersionsPanel, ChangeComparison, RequirementPage, SegmentedControl, Stat, Stats, DsInput, Alert, Badge, DecisionBar, Tabs, Icon, MemberPicker, Loading, Skeleton],
  providers: [MentionDirectory],
  templateUrl: './project-overview.html',
  styleUrls: ['./project-overview.css', './grouped-baseline.css', './change-reviews.css', './spec-detail.css', './review-columns.css', './spec-overview.css', './discussion-panel.css'],
})
export class ProjectOverview implements OnDestroy {
  readonly projectRef = input.required<string>();
  /** The message a My reviews link points at, marked in its thread until the selection changes (SP-RV-0016). */
  protected readonly focusedMessage = signal<string | null>(null);
  private readonly mentionDirectory = inject(MentionDirectory);
  readonly back = output<void>();
  readonly headerNavigation = input(false);
  readonly backLabel = computed(() => this.selectedFile() ? (this.selectedSpec() && !this.comparisonChange() ? '← Baseline specs' : '← Back to overview') : '← All projects');
  goBack(): void { if (this.selectedFile()) this.closeFiles(); else this.back.emit(); }
  readonly section = input<'overview' | 'changes' | 'archive'>('overview');
  readonly sectionChange = output<'overview' | 'changes' | 'archive'>();
  readonly specDetailChange = output<boolean>();
  readonly settings = output<ProjectDto>();
  /** The navigator as a sheet on narrow screens; it closes once an entry is chosen. */
  readonly navOpen = input(false);
  /** Shows the navigator as an icon rail with only the Specs and Changes buttons (workspace-navigation). */
  readonly navCollapsed = input(false);
  /** Another workspace section (My reviews, Analytics, Settings) fills the content area; the navigator stays for this project. */
  readonly away = input(false);
  readonly navClosed = output<void>();
  protected readonly project = signal<ProjectDto | null>(null);
  protected readonly state = signal<'loading' | 'ready' | 'unavailable'>('loading');
  protected readonly connection = signal<GitHubConnectionDto | null>(null);
  protected readonly connectionState = signal<'loading' | 'ready' | 'error'>('loading');
  protected readonly snapshot = signal<OpenSpecSnapshotDto | null>(null);
  protected readonly snapshotState = signal<'loading' | 'ready' | 'error'>('loading');
  protected readonly pullRequests = signal<ChangePullRequestCollectionDto | null>(null);
  protected readonly prError = signal('');
  protected readonly selectedPr = signal<ChangePullRequestDto | null>(null);
  /** Open PRs the last sync could not import (SP-O-0012). */
  protected readonly failedPullRequests = computed(() => (this.pullRequests()?.pullRequests ?? []).filter(pr => pr.state === 'OPEN' && pr.error));
  protected readonly activeChanges = computed(() => {
    const prs = this.pullRequests()?.pullRequests ?? [];
    const entries = [...prs].filter(pr => pr.state === 'OPEN').sort((a, b) => b.updatedAt.getTime() - a.updatedAt.getTime() || a.number - b.number)
      .flatMap(pr => {
        const summary = snapshotSummary(pr.files);
        return [...summary.active, ...summary.archived].map(change => ({ ...change, archived: false, key: `pr:${pr.repositoryId}:${pr.number}:${change.path}`, pr }));
      });
    const paths = new Set(entries.map(entry => entry.path));
    return [...entries, ...this.summary().active.filter(change => !paths.has(change.path)).map(change => ({ ...change, key: change.path, pr: undefined }))];
  });
  protected readonly viewSnapshot = computed(() => {
    const pr = this.selectedPr();
    return pr ? { sourceCommitSha: pr.headSha, syncedAt: this.pullRequests()?.lastSuccessfulAt ?? pr.updatedAt } : this.snapshot();
  });
  protected readonly refreshing = signal(false);
  protected readonly refreshError = signal('');
  protected readonly reviews = signal<ChangeReviewSummaryDto[]>([]);
  protected readonly reviewsState = signal<'loading' | 'ready' | 'error'>('loading');
  protected readonly selectedChange = signal<string | null>(null);
  // Requesters of changes, keyed by change name so a PR, open and archived change share one (SP-RV-0052).
  protected readonly changeRequesters = signal<ReadonlyMap<string, ChangeRequesterDto>>(new Map());
  protected readonly requestersState = signal<'loading' | 'ready' | 'error'>('loading');
  protected readonly requesterSaveError = signal('');
  /** '' is anyone, 'me' the signed-in member, otherwise a requester's subject (SP-RV-0053). */
  protected readonly requesterFilter = signal('');
  protected readonly requesterOptions = computed(() => {
    const people = new Map<string, string>();
    for (const item of this.changeRequesters().values()) if (item.requester) people.set(item.requester.subject, item.requester.displayName);
    return [...people].map(([subject, name]) => ({ subject, name })).sort((a, b) => a.name.localeCompare(b.name));
  });
  protected requesterOf(name: string): ChangeRequesterDto | undefined { return this.changeRequesters().get(changeName(name)); }
  private matchesRequester(name: string): boolean {
    const filter = this.requesterFilter(), subject = filter === 'me' ? this.viewerSubject() : filter;
    return !filter || this.requesterOf(name)?.requester?.subject === subject;
  }
  protected readonly filteredChanges = computed(() => this.activeChanges().filter(change => this.matchesRequester(change.name)));
  protected readonly filteredArchives = computed(() => this.archivedChanges().filter(change => this.matchesRequester(change.name)));
  protected readonly visibleChanges = computed(() => this.section() === 'overview' ? this.filteredChanges().slice(0, 10) : this.filteredChanges());
  protected readonly archivedChanges = computed(() => [...this.summary().archived].sort((a, b) => (this.archiveDate(b.name) ?? '').localeCompare(this.archiveDate(a.name) ?? '') || a.name.localeCompare(b.name)));
  protected readonly visibleArchives = computed(() => this.section() === 'overview' ? this.filteredArchives().slice(0, 10) : this.filteredArchives());
  protected readonly comparisonChange = computed(() => {
    const key = this.selectedChange();
    const change = this.activeChanges().find(item => item.key === key) ?? this.archivedChanges().map(item => ({ ...item, key: item.path, pr: undefined })).find(item => item.key === key);
    return change?.files.some(file => deltaSpecPath.test(file.path)) ? change : undefined;
  });
  // Only strictly earlier dates: archive folders record a day, not the order of same-day changes (SP-RV-0006).
  protected readonly earlierArchives = computed(() => {
    const change = this.comparisonChange(), archives = this.archivedChanges();
    if (!change?.archived) return [];
    const date = this.archiveDate(change.name);
    const earlier = date ? archives.filter(item => (this.archiveDate(item.name) ?? '') < date) : archives.slice(archives.findIndex(item => item.path === change.path) + 1);
    return earlier.map(item => item.files);
  });
  protected readonly laterArchives = computed(() => {
    const change = this.comparisonChange(), date = change?.archived ? this.archiveDate(change.name) : null;
    return date ? this.archivedChanges().filter(item => (this.archiveDate(item.name) ?? '') > date).map(item => item.files) : [];
  });
  protected readonly sameDayArchives = computed(() => {
    const change = this.comparisonChange(), date = change?.archived ? this.archiveDate(change.name) : null;
    return date ? this.archivedChanges().filter(item => item.path !== change!.path && this.archiveDate(item.name) === date).map(item => item.files) : [];
  });
  protected readonly selectedReview = computed(() => this.reviews().find(review => review.changePath === this.selectedChange()));
  protected reviewers(review: ChangeReviewSummaryDto): string[] { return [...new Set(review.requirements.flatMap(item => item.decidedBy ? [item.decidedBy.displayName] : []))]; }
  protected readonly reviewByPath = computed(() => new Map(this.reviews().map(review => [review.changePath, review])));
  protected readonly decisionSaving = signal(false);
  protected readonly decisionError = signal('');
  /** SP-RV-0058: shown to the member whose decision left every requirement of the PR approved. */
  protected readonly approvalNotice = signal<{ key: string; number: number } | null>(null);
  /** SP-RV-0059: the GitHub approval outcome of the selected PR's saved head; `sending` is local to the completing decision. */
  protected readonly approvalStatus = signal<{ key: string; status: PullRequestApprovalDtoStatusEnum } | null>(null);
  private readonly approvalSending = signal<string | null>(null);
  private approvalRequest = 0;
  protected readonly currentApprovalNotice = computed(() => {
    const notice = this.approvalNotice(), pr = this.selectedPr();
    return notice && pr && notice.key === approvalKey(pr) ? notice : null;
  });
  protected readonly approvalLabel = computed(() => {
    const pr = this.selectedPr(), status = this.approvalStatus();
    const key = pr ? approvalKey(pr) : null;
    if (!key || status?.key !== key) return null;
    if (status.status === 'NONE') return this.approvalSending() === key ? 'Sending approval to GitHub' : null;
    return approvalLabels[status.status];
  });
  protected readonly history = signal<readonly DecisionEventDto[] | null>(null);
  protected readonly historyState = signal<ActivityState>('idle');
  // SP-RV-0026: decisions on the baseline spec shown in the detail view.
  protected readonly baselineReviews = signal<ChangeReviewSummaryDto[]>([]);
  protected readonly baselineReviewsState = signal<'loading' | 'ready' | 'error'>('loading');
  // SP-RV-0029/0030: review rollups for the baseline overview, keyed by capability.
  protected readonly baselineByCapability = computed(() => new Map(this.baselineReviews().map(review => [review.changePath.replace(/^specs\//, ''), review])));
  protected readonly baselineTotals = computed(() => sumCounts(this.baselineReviews()));
  protected readonly domainCounts = computed(() => new Map(this.domains().map(domain => [domain.code, this.countsOf(domain.items)])));
  protected readonly rollup = reviewRollup;
  protected readonly rollupLabels = rollupLabels;
  protected readonly rollupTones = rollupTones;
  protected readonly reviewFilter = signal<'ALL' | 'NEEDS_DECISION' | 'BLOCKED' | 'APPROVED'>('ALL');
  protected readonly reviewFilterOptions = computed(() => {
    const items = this.summary().baseline;
    const count = (filter: 'NEEDS_DECISION' | 'BLOCKED' | 'APPROVED') => items.filter(item => this.matchesReview(item.capability, filter)).length;
    return [{ value: 'ALL' as const, label: `All · ${items.length}` }, { value: 'NEEDS_DECISION' as const, label: `Needs a decision · ${count('NEEDS_DECISION')}` },
      { value: 'BLOCKED' as const, label: `Blocked · ${count('BLOCKED')}` }, { value: 'APPROVED' as const, label: `Approved · ${count('APPROVED')}` }];
  });
  // SP-RV-0031: requirement filter and outcome labels in the baseline spec view.
  protected readonly requirementFilter = signal<'ALL' | 'PENDING' | 'CHANGES_REQUESTED' | 'REJECTED'>('ALL');
  protected readonly requirementFilterOptions = computed(() => {
    const review = this.baselineReview();
    return [{ value: 'ALL' as const, label: 'All', icon: 'list' as const, count: review?.total ?? 0 }, { value: 'PENDING' as const, label: 'Needs a decision', icon: 'clock' as const, count: review?.pending ?? 0 },
      { value: 'CHANGES_REQUESTED' as const, label: 'Changes requested', icon: 'pencil' as const, count: review?.changesRequested ?? 0 }, { value: 'REJECTED' as const, label: 'Rejected', icon: 'cross' as const, count: review?.rejected ?? 0 }];
  });
  protected readonly outcomeLabels:Readonly<Record<string, string>> = { PENDING: 'Needs a decision', APPROVED: 'Approved', CHANGES_REQUESTED: 'Changes requested', REJECTED: 'Rejected' };
  protected readonly outcomeTones: Readonly<Record<string, 'neutral' | 'added' | 'modified' | 'removed'>> = { PENDING: 'neutral', APPROVED: 'added', CHANGES_REQUESTED: 'modified', REJECTED: 'removed' };
  /** Pending requirements whose newest audit event was on earlier text (SP-RV-0031); the trail is newest first. */
  protected readonly decidedOnEarlierText = computed(() => {
    const newest = new Map<string, DecisionEventDto>();
    for (const event of this.baselineHistory() ?? []) if (!newest.has(event.requirement)) newest.set(event.requirement, event);
    return new Set((this.baselineReview()?.requirements ?? []).filter(item => item.decision === 'PENDING' && newest.get(item.requirement)?.current === false).map(item => item.requirement));
  });
  protected readonly baselineHistory = signal<readonly DecisionEventDto[] | null>(null);
  protected readonly baselineHistoryState = signal<ActivityState>('idle');
  protected readonly baselineReview = computed(() => {
    const file = this.selectedFile();
    return file && !file.archived && file.path.startsWith('specs/') ? this.baselineReviews().find(review => review.changePath === `specs/${this.specCapability()}`) ?? null : null;
  });
  private baselineRequest = 0;
  // Effects key on the path only: a recorded decision replaces the review object but must not reload its threads and trail.
  private readonly baselinePath = computed(() => this.baselineReview()?.changePath);
  // The requirement page of a baseline spec (SP-RV-0037); heading, thread and version live in the URL.
  protected readonly selectedRequirement = signal<string | null>(null);
  protected readonly requirementSelection = signal<RequirementSelection | null>(null);
  protected readonly baselineThreads = signal<readonly ChangeRequestThreadDto[] | null>(null);
  protected readonly baselineThreadsError = signal('');
  protected readonly requirementVersions = signal<readonly RequirementVersionDto[] | null>(null);
  private baselineThreadsRequest = 0;
  private versionsRequest = 0;
  /** Unresolved thread count per baseline requirement heading (SP-RV-0026). */
  protected readonly openThreadCounts = computed(() => {
    const counts = new Map<string, number>();
    for (const thread of this.baselineThreads() ?? []) if (thread.status !== 'RESOLVED') counts.set(thread.requirement, (counts.get(thread.requirement) ?? 0) + 1);
    return counts;
  });
  /** The requirement page of a current baseline spec (SP-RV-0037) or of an active or PR change's delta spec (SP-RV-0043). */
  protected readonly requirementPage = computed(() => {
    const heading = this.selectedRequirement(), file = this.selectedFile();
    if (!heading || !file) return null;
    const own = <T extends { path: string; requirement: string }>(items: readonly T[] | null) => items && items.filter(item => item.requirement === heading && item.path === file.path);
    const around = <T extends { heading: string }>(requirements: readonly T[], at = (item: T) => item.heading === heading) => {
      const index = requirements.findIndex(at);
      return { index, requirement: requirements[index] ?? null, position: index + 1, total: requirements.length,
        previous: index > 0 ? requirements[index - 1] : null, next: index >= 0 ? requirements[index + 1] ?? null : null };
    };
    const change = this.comparisonChange();
    if (change && deltaSpecPath.test(file.path)) {
      // Position and steps span every delta spec, so a heading is matched with its path (SP-RV-0043).
      const rows = this.changeGroups().flatMap(group => group.rows.map(row => ({ ...row, path: group.file.path, spec: group.name })));
      const place = around(rows, row => row.path === file.path && row.heading === heading);
      // The other changes to the same requirement; an archived change is read-only and has no review activity (SP-RV-0043).
      const others = this.requirementChanges(heading).filter(item => item.key !== change.key);
      return { ...place, heading, change, name: change.name, spec: place.requirement?.spec ?? null, strip: rows.map(row => row.operation), operation: place.requirement?.operation ?? null,
        review: change.archived ? undefined : this.selectedReview()?.requirements.find(item => item.path === file.path && item.requirement === heading),
        events: change.archived ? [] : own(this.history()), eventsState: change.archived ? 'ready' as const : this.historyState(),
        threads: change.archived ? [] : own(this.threads()), threadsError: change.archived ? '' : this.threadError(), changes: others };
    }
    if (!this.baselineReview()) return null;
    return { ...around(this.renderedSpec().requirements), heading, change: null, name: this.specCapability() ?? '', spec: null, strip: [], operation: null,
      review: this.baselineRequirement(heading), events: own(this.baselineHistory()), eventsState: this.baselineHistoryState(),
      threads: own(this.baselineThreads()), threadsError: this.baselineThreadsError(), changes: this.requirementChanges(heading) };
  });
  private deltaRows(content: string) {
    const rendered = specDocument(content).requirements;
    return deltaRequirements(content).map(item => {
      const found = rendered.find(requirement => requirement.heading === item.heading);
      const id = /^`([^`]+)`/.exec(item.heading);
      return { ...(found ?? { title: id ? item.heading.slice(id[0].length).trimStart() : item.heading, id: id?.[1] ?? '', heading: item.heading, blocks: [], scenarios: [] }), operation: item.operation as string };
    });
  }
  /** A passage or scenario quoted in the embedded comparison; a new object per quote. */
  protected readonly pageQuote = signal<{ text: string } | null>(null);
  /** Requirement the comparison selects when opened from a requirement page's change list (SP-RV-0045). */
  protected readonly comparisonHeading = signal<string | null>(null);

  /** Open and archived changes whose delta spec for this capability touches the heading, by name or former name. */
  private requirementChanges(heading: string): (RequirementChange & { file: OpenSpecSnapshotFileDto })[] {
    const capability = this.specCapability();
    if (!capability) return [];
    const touch = (files: readonly OpenSpecSnapshotFileDto[]) => files.filter(file => file.path.endsWith(`/specs/${capability}/spec.md`))
      .flatMap(file => deltaRequirements(file.content).filter(item => item.heading === heading || item.from === heading).map(item => ({ file, operation: item.operation })))[0];
    const proposed = this.activeChanges().flatMap(change => { const hit = touch(change.files); return hit ? [{ key: change.key, name: change.name, applied: false, pr: change.pr?.number, ...hit }] : []; });
    const applied = this.archivedChanges().flatMap(change => { const hit = touch(change.files); return hit ? [{ key: change.path, name: change.name, applied: true, date: this.archiveDate(change.name) ?? undefined, ...hit }] : []; });
    return [...proposed, ...applied];
  }

  protected openRequirementChange(entry: RequirementChange): void {
    const heading = this.selectedRequirement();
    const change = entry.applied ? this.archivedChanges().find(item => item.path === entry.key) : this.activeChanges().find(item => item.key === entry.key);
    const file = this.requirementPage()?.changes.find(item => item.key === entry.key)?.file;
    if (!change || !file) return;
    this.openChange(change, file);
    // Land on this requirement's page inside the change, like a baseline requirement (SP-RV-0045).
    if (heading) this.openChangeRequirement({ path: file.path, heading });
  }
  protected readonly threads = signal<readonly ChangeRequestThreadDto[] | null>(null);
  protected readonly threadSaving = signal(false);
  protected readonly threadError = signal('');
  protected readonly viewerSubject = computed(() => this.auth.user()?.profile?.sub ?? '');
  protected readonly viewerName = computed(() => { const profile = this.auth.user()?.profile; return profile?.name ?? profile?.preferred_username ?? ''; });
  protected readonly statusLabels: Readonly<Record<string, string>> = { NOT_STARTED: 'Not started', IN_REVIEW: 'In review', APPROVED: 'Approved', REJECTED: 'Rejected', CHANGES_REQUESTED: 'Changes requested', MIXED: 'Mixed decisions', PENDING: 'Pending' };
  protected readonly query = signal('');
  protected readonly grouped = signal(true);
  protected readonly groupingOptions = [{ value: true, label: 'Grouped' }, { value: false, label: 'All specs' }];
  protected readonly collapsed = signal<ReadonlySet<string>>(new Set());
  protected readonly domains = computed(() => groupBaseline(this.summary().baseline));
  protected readonly matchingDomains = computed(() => {
    const matches = new Set(this.matchingSpecs().map(item => item.file.path));
    return this.domains().map(domain => ({ ...domain, items: domain.items.filter(item => matches.has(item.file.path)) })).filter(domain => domain.items.length);
  });
  protected readonly selectedFiles = signal<readonly OpenSpecSnapshotFileDto[]>([]);
  protected readonly selectedFile = signal<OpenSpecSnapshotFileDto | null>(null);
  protected readonly sourceMode = signal(false);
  protected readonly formatOptions = [{ value: false, label: 'Rendered' }, { value: true, label: 'Source' }];
  protected readonly expandedRequirements = signal<ReadonlySet<string>>(new Set());
  protected readonly specCapability = computed(() => /(?:^|\/)specs\/(.+)\/spec\.md$/.exec(this.selectedFile()?.path ?? '')?.[1] ?? null);
  protected readonly selectedSpec = computed(() => this.specCapability() !== null);
  protected readonly renderedSpec = computed(() => this.selectedFile() ? specDocument(this.selectedFile()!.content) : { introduction: [], requirements: [] });
  protected readonly selectedSpecCounts = computed(() => headingCounts(this.selectedFile()?.content ?? ''));
  protected readonly relatedChanges = computed(() => this.relatedSpecChanges(this.activeChanges()));
  protected readonly versionEntries = computed<ArchivedVersion[]>(() => this.relatedArchives().map(change => ({ id: change.path, name: change.name, date: this.archiveDate(change.name) ?? 'Archived' })));
  protected openVersion(version: ArchivedVersion): void {
    const change = this.relatedArchives().find(item => item.path === version.id);
    if (change) this.openRelatedChange(change);
  }
  protected readonly relatedArchives = computed(() => this.relatedSpecChanges(this.archivedChanges()));
  /** Open changes (baseline and PRs) and archived versions touching each baseline capability's spec; the current baseline adds version 1 (SP-RV-0055). */
  protected readonly changeCounts = computed(() => capabilityCounts(this.activeChanges()));
  protected readonly versionCounts = computed(() => capabilityCounts(this.archivedChanges()));
  protected domainCount(counts: ReadonlyMap<string, number>, items: readonly { capability: string }[]): number {
    return items.reduce((total, item) => total + (counts.get(item.capability) ?? 0), 0);
  }
  protected readonly summary = computed(() => snapshotSummary(this.snapshot()?.files ?? []));
  protected readonly matchingSpecs = computed(() => {
    const query = this.query().toLowerCase();
    return this.domains().flatMap(domain => domain.items.filter(item => `${domain.name} ${domain.code} ${item.name} ${item.capability}\n${item.file.content}`.toLowerCase().includes(query) && this.matchesReview(item.capability, this.reviewFilter()))).sort((a, b) => a.capability.localeCompare(b.capability));
  });
  // The navigator (workspace-navigation): Specs | Changes, domains and archive dates that fold open.
  protected readonly navMode = computed(() => this.section() === 'overview' ? 'specs' : 'changes');
  protected readonly navModeOptions = computed((): Tab[] => [{ id: 'nav-specs', label: 'Specs', icon: 'specs', count: this.summary().baseline.length }, { id: 'nav-changes', label: 'Changes', icon: 'changes', count: this.activeChanges().length }]);
  private readonly navDomains = signal<ReadonlySet<string>>(new Set());
  private readonly navDates = signal<ReadonlySet<string> | null>(null);
  protected readonly navDomainOpen = (code: string) => this.navDomains().has(code);
  /** Archived changes by date prefix, newest first; they are already sorted by date (SP-P-0017). */
  protected readonly archiveGroups = computed(() => {
    const archived = this.filteredArchives();
    const groups: { date: string; changes: typeof archived }[] = [];
    for (const change of archived) {
      const date = this.archiveDate(change.name) ?? 'Undated', last = groups[groups.length - 1];
      if (last?.date === date) last.changes.push(change); else groups.push({ date, changes: [change] });
    }
    return groups;
  });
  protected navDateOpen(date: string): boolean { return (this.navDates() ?? new Set([this.archiveGroups()[0]?.date])).has(date); }
  protected toggleNavDomain(code: string): void { this.navDomains.update(value => { const next = new Set(value); if (next.has(code)) next.delete(code); else next.add(code); return next; }); }
  protected toggleNavDate(date: string): void {
    const open = new Set(this.navDates() ?? [this.archiveGroups()[0]?.date]);
    if (open.has(date)) open.delete(date); else open.add(date);
    this.navDates.set(open);
  }
  protected setNavMode(tab: string): void { this.sectionChange.emit(tab === 'nav-specs' ? 'overview' : 'changes'); }
  protected navChoose(event: Event): void {
    if (!(event.target as HTMLElement).closest('.nav-item')) return;
    this.navClosed.emit();
    // Choosing a spec or change from another section returns to the project with that selection.
    if (this.away()) this.sectionChange.emit(this.section());
  }

  // The requirement list beside the detail (SP-RV-0026, SP-RV-0031): a baseline spec, or an open, PR or archived change's delta spec.
  // A spec link shows the list and detail columns while loading, so the page doesn't swap layouts once the snapshot arrives.
  protected readonly loadingSpecLink = computed(() => (this.state() === 'loading' || this.snapshotState() === 'loading') && new URLSearchParams(window.location.search).has('spec'));
  protected readonly listKind = computed(() => {
    const file = this.selectedFile();
    if (!file) return null;
    // A baseline spec without review data keeps its collapsible view (SP-P-0018).
    if (!file.archived && file.path.startsWith('specs/')) return this.baselineReviewsState() !== 'ready' || this.baselineReview() ? 'spec' as const : null;
    const change = this.comparisonChange();
    return change && deltaSpecPath.test(file.path) ? 'change' as const : null;
  });
  protected readonly specEntry = computed(() => {
    const capability = this.specCapability();
    const domain = this.domains().find(item => item.items.some(entry => entry.capability === capability));
    return { domain: domain?.name ?? '', name: domain?.items.find(entry => entry.capability === capability)?.name ?? capability ?? '' };
  });
  protected readonly changeDeltaFiles = computed(() => this.selectedFiles().filter(file => deltaSpecPath.test(file.path)));
  // Every delta spec's requirements, grouped under their spec, so the list spans the whole change.
  protected readonly changeGroups = computed(() => {
    const review = this.selectedReview();
    const open = new Map<string, number>();
    for (const thread of this.threads() ?? []) if (thread.status !== 'RESOLVED') open.set(`${thread.path}\n${thread.requirement}`, (open.get(`${thread.path}\n${thread.requirement}`) ?? 0) + 1);
    return this.changeDeltaFiles().map(file => ({ file, name: file.path.split('/specs/')[1].slice(0, -8),
      rows: this.deltaRows(file.content ?? '').map(item => ({ ...item, review: review?.requirements.find(entry => entry.path === file.path && entry.requirement === item.heading), open: open.get(`${file.path}\n${item.heading}`) ?? 0 })) }));
  });
  protected readonly operationLabels: Readonly<Record<string, string>> = { ADDED: 'Added', MODIFIED: 'Modified', REMOVED: 'Removed', RENAMED: 'Renamed' };
  protected readonly operationTones: Readonly<Record<string, 'added' | 'modified' | 'removed' | 'neutral'>> = { ADDED: 'added', MODIFIED: 'modified', REMOVED: 'removed', RENAMED: 'neutral' };
  // The spec overview's tabs, as on the requirement page (SP-RV-0031, SP-RV-0055).
  protected readonly specTab = signal('spec-purpose');
  protected readonly specTabs = computed<Tab[]>(() => [{ id: 'spec-purpose', label: 'Purpose' }, { id: 'spec-discussions', label: `Discussions ${this.specOpenThreads().length}` }, { id: 'spec-versions', label: `Versions ${this.versionEntries().length + 1}` }, { id: 'spec-changes', label: `Open changes ${this.relatedChanges().length}` }]);
  private readonly specThreads = computed(() => (this.baselineThreads() ?? []).filter(thread => thread.path === this.selectedFile()?.path));
  protected readonly specOpenThreads = computed(() => this.specThreads().filter(thread => thread.status !== 'RESOLVED'));
  protected readonly specResolvedThreads = computed(() => this.specThreads().filter(thread => thread.status === 'RESOLVED'));
  protected readonly showResolvedSpecThreads = signal(false);
  protected readonly threadStatusLabels: Readonly<Record<string, string>> = { OPEN: 'Open', ADDRESSED: 'Addressed', RESOLVED: 'Resolved' };
  /** A thread's requirement by ID, or by title when it has none. */
  protected requirementLabel(heading: string): string { return this.renderedSpec().requirements.find(item => item.heading === heading)?.id || heading; }
  protected replies(thread: ChangeRequestThreadDto): number { return thread.messages.filter(message => message.kind === 'REPLY').length; }
  private readonly detail = viewChild<ElementRef<HTMLElement>>('detail');

  private readonly auth = inject(AuthenticationService);
  private readonly config = new Configuration({ basePath: window.location.origin, accessToken: () => this.auth.user()?.access_token ?? '' });
  private readonly projectApi = new ProjectApi(this.config);
  private readonly githubApi = new GitHubApi(this.config);
  private readonly openSpecApi = new OpenSpecApi(this.config);
  private readonly reviewApi = new ReviewApi(this.config);
  private readonly commentApi = new CommentApi(this.config);
  private readonly prApi = new OpenSpecPullRequestApi(this.config);
  private generation = 0;
  private readonly popState = () => this.restoreSelectedSpec();
  private reviewRequest = 0;
  private historyRequest = 0;
  private threadsRequest = 0;
  private previousSection: 'overview' | 'changes' | 'archive' = 'overview';
  private sectionInitialized = false;
  private wasAway = false;

  constructor() {
    window.addEventListener('popstate', this.popState);
    effect(() => this.mentionDirectory.projectRef.set(this.projectRef()));
    effect(() => this.specDetailChange.emit(this.selectedSpec()));
    effect(() => {
      const section = this.section(), away = this.away();
      // Returning from a workspace section (e.g. a My reviews link) may land on the same section with a new spec in the URL.
      if (this.sectionInitialized && !away && (section !== this.previousSection || this.wasAway)) untracked(() => this.restoreSelectedSpec());
      this.previousSection = section; this.wasAway = away; this.sectionInitialized = true;
    });
    effect(() => {
      const review = this.baselinePath(); this.viewSnapshot();
      untracked(() => {
        this.baselineHistory.set(null); this.baselineHistoryState.set('idle'); this.requirementFilter.set('ALL');
        this.baselineThreadsRequest++; this.baselineThreads.set(null); this.baselineThreadsError.set('');
        if (review) { void this.loadBaselineHistory(); void this.loadBaselineThreads(); }
      });
    });
    effect(() => {
      const heading = this.selectedRequirement(), path = this.selectedFile()?.path; this.viewSnapshot(); this.selectedPr();
      untracked(() => { this.versionsRequest++; this.requirementVersions.set(null); if (heading && path) void this.loadRequirementVersions(); });
    });
    effect(() => {
      const key = this.selectedChange(); this.viewSnapshot();
      untracked(() => {
        this.historyRequest++; this.history.set(null); this.historyState.set('idle');
        this.threadsRequest++; this.threads.set(null); this.threadError.set('');
        if (key && this.activeChanges().some(item => item.key === key)) { void this.loadHistory(); void this.loadThreads(); }
      });
    });
    effect(() => {
      const capability = this.specCapability();
      const code = capability ? this.domains().find(item => item.items.some(entry => entry.capability === capability))?.code : undefined;
      if (code !== undefined) untracked(() => this.navDomains.update(value => value.has(code) ? value : new Set([...value, code])));
    });
    effect(() => { this.selectedFile(); untracked(() => { this.specTab.set('spec-purpose'); this.showResolvedSpecThreads.set(false); }); });
    effect(() => { const pr = this.selectedPr(); untracked(() => void this.loadApproval(pr)); });
    effect(() => {
      const ref = this.projectRef();
      untracked(() => void this.load(ref));
    });
    effect(() => {
      const change = this.comparisonChange(), sha = this.snapshot()?.sourceCommitSha;
      untracked(() => void this.loadPriorSpecs(change?.archived ? change.name : null, sha));
    });
  }

  // Saved baselines each archived change replaced (SP-O-0008); null keeps the comparison on reconstruction.
  protected readonly priorSpecs = signal<OpenSpecPriorSpecDto[] | null>(null);
  private priorRequest = 0;
  private async loadPriorSpecs(archive: string | null, commitSha: string | undefined): Promise<void> {
    const request = ++this.priorRequest; this.priorSpecs.set(null);
    if (!archive || !commitSha) return;
    try {
      const specs = await this.openSpecApi.getOpenSpecPriorSpecs({ ref: this.projectRef(), commitSha, archive });
      if (request === this.priorRequest) this.priorSpecs.set(specs);
    } catch { /* Reconstruction from earlier archives remains the fallback. */ }
  }

  ngOnDestroy(): void { this.generation++; window.removeEventListener('popstate', this.popState); }

  protected async load(ref = this.projectRef()): Promise<void> {
    const generation = ++this.generation;
    this.state.set('loading'); this.prError.set('');
    this.project.set(null); this.snapshot.set(null); this.pullRequests.set(null); this.selectedPr.set(null); this.connection.set(null); this.reviews.set([]); this.reviewRequest++;
    this.baselineReviews.set([]); this.baselineReviewsState.set('loading'); this.baselineRequest++; this.reviewFilter.set('ALL');
    this.decisionSaving.set(false); this.query.set(''); this.grouped.set(true); this.collapsed.set(new Set()); this.closeFiles(false); this.refreshing.set(false); this.refreshError.set('');
    this.snapshotState.set('loading'); this.connectionState.set('loading');
    try {
      const project = await this.projectApi.getProject({ ref });
      if (generation !== this.generation) return;
      this.project.set(project); this.state.set('ready');
      await Promise.all([this.loadConnection(generation), this.loadSnapshot(generation), this.loadPullRequests(generation), this.loadRequesters(generation)]);
    } catch {
      if (generation === this.generation) this.unavailable();
    }
  }

  private unavailable(): void {
    this.generation++;
    this.project.set(null); this.snapshot.set(null); this.pullRequests.set(null); this.selectedPr.set(null); this.connection.set(null); this.reviews.set([]); this.reviewRequest++; this.closeFiles();
    this.state.set('unavailable'); this.refreshing.set(false);
  }

  private async denyAccess(error: unknown, generation: number): Promise<boolean> {
    if (generation !== this.generation) return true;
    if (error instanceof ResponseError && error.response.status === 404) {
      try {
        await this.projectApi.getProject({ ref: this.projectRef() });
        return generation !== this.generation;
      } catch (accessError) {
        if (generation !== this.generation) return true;
        error = accessError;
      }
    }
    if (error instanceof ResponseError && [401, 403, 404].includes(error.response.status)) {
      this.unavailable();
      return true;
    }
    return false;
  }

  protected async loadConnection(generation = this.generation): Promise<void> {
    this.connectionState.set('loading');
    try {
      const connection = await this.githubApi.getGitHubConnection({ ref: this.projectRef() });
      if (generation !== this.generation) return;
      this.connection.set(connection); this.connectionState.set('ready');
    } catch (error) {
      if (!await this.denyAccess(error, generation)) this.connectionState.set('error');
    }
  }

  protected async loadSnapshot(generation = this.generation): Promise<void> {
    if (this.refreshing()) return;
    this.snapshotState.set('loading');
    try {
      const ref = this.projectRef();
      const snapshots = await this.openSpecApi.listOpenSpecSnapshots({ ref });
      if (generation !== this.generation) return;
      const latest = [...snapshots].sort((a, b) => b.syncedAt.getTime() - a.syncedAt.getTime())[0];
      const snapshot = latest ? await this.openSpecApi.getOpenSpecSnapshot({ ref, commitSha: latest.sourceCommitSha }) : null;
      if (generation !== this.generation) return;
      this.snapshot.set(snapshot); this.snapshotState.set('ready'); this.closeFiles(false); this.restoreSelectedSpec();
      if (snapshot) { void this.loadReviews(); void this.loadBaselineReviews(); }
    } catch (error) {
      if (!await this.denyAccess(error, generation)) this.snapshotState.set('error');
    }
  }

  protected async refresh(): Promise<void> {
    if (this.refreshing() || this.snapshotState() === 'loading' || !this.connection()?.connected || this.connectionState() !== 'ready') return;
    const generation = this.generation;
    const ref = this.projectRef();
    this.refreshing.set(true); this.refreshError.set('');
    const prRefresh = this.refreshPullRequests(generation);
    try {
      const summary = await this.openSpecApi.syncOpenSpecSnapshot({ ref, idempotencyKey: crypto.randomUUID() });
      if (generation !== this.generation) return;
      const snapshot = await this.openSpecApi.getOpenSpecSnapshot({ ref, commitSha: summary.sourceCommitSha });
      if (generation !== this.generation) return;
      this.snapshot.set(snapshot); this.snapshotState.set('ready'); this.closeFiles();
      if (snapshot) { void this.loadReviews(); void this.loadBaselineReviews(); }
      await this.loadConnection(generation);
    } catch (error) {
      if (!await this.denyAccess(error, generation)) {
        this.refreshError.set(this.snapshot() ? 'Refresh failed. The last successful snapshot is still available. Try again.' : 'Refresh failed. Try again.');
        await this.loadConnection(generation);
      }
    } finally {
      await prRefresh;
      if (generation === this.generation) this.refreshing.set(false);
    }
  }

  protected archiveDate(name: string): string | null {
    const date = /^(\d{4}-\d{2}-\d{2})(?:-|$)/.exec(name)?.[1];
    return date && !Number.isNaN(Date.parse(date)) && new Date(date).toISOString().slice(0, 10) === date ? date : null;
  }

  protected navigateSection(event: MouseEvent, section: 'overview' | 'changes' | 'archive'): void {
    if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return;
    event.preventDefault(); this.sectionChange.emit(section);
  }

  protected async loadPullRequests(generation = this.generation): Promise<void> {
    try {
      const collection = await this.prApi.listOpenSpecChangePullRequests({ ref: this.projectRef() });
      if (generation === this.generation) { this.pullRequests.set(collection); this.prError.set(collection.error ?? ''); if (new URLSearchParams(window.location.search).has('pr')) this.restoreSelectedSpec(); void this.loadReviews(); }
    } catch (error) {
      if (generation === this.generation && !await this.denyAccess(error, generation)) this.prError.set('PR changes could not be loaded. Retry PR changes.');
    }
  }

  protected async retryPullRequests(): Promise<void> {
    if (!this.pullRequests()?.error || !this.connection()?.connected) { await this.loadPullRequests(); return; }
    if (this.refreshing()) return;
    const generation = this.generation;
    this.refreshing.set(true);
    try { await this.refreshPullRequests(generation); }
    finally { if (generation === this.generation) this.refreshing.set(false); }
  }

  private async refreshPullRequests(generation: number): Promise<void> {
    try {
      const collection = await this.prApi.syncOpenSpecChangePullRequests({ ref: this.projectRef(), idempotencyKey: crypto.randomUUID() });
      if (generation === this.generation) { this.pullRequests.set(collection); this.prError.set(collection.error ?? ''); if (new URLSearchParams(window.location.search).has('pr')) this.restoreSelectedSpec(); void this.loadReviews(); }
    } catch (error) {
      if (generation === this.generation && !await this.denyAccess(error, generation)) {
        if (error instanceof ResponseError && error.response.status === 409) {
          this.prError.set('PR discovery is already in progress. Try Refresh again shortly.');
        } else {
          await this.loadPullRequests(generation);
          if (generation === this.generation && !this.pullRequests()?.error) this.prError.set('PR refresh failed. Saved PR changes remain available. Try Refresh again.');
        }
      }
    }
  }

  protected toggleDomain(code: string): void {
    this.collapsed.update(current => {
      const next = new Set(current);
      if (next.has(code)) next.delete(code); else next.add(code);
      return next;
    });
  }

  protected toggleAllDomains(): void {
    this.collapsed.set(this.collapsed().size ? new Set() : new Set(this.domains().map(domain => domain.code)));
  }

  protected async loadReviews(): Promise<void> {
    const snapshot = this.viewSnapshot();
    if (!snapshot && !this.pullRequests()?.available) return;
    const generation = this.generation;
    const request = ++this.reviewRequest;
    this.reviews.set([]); this.reviewsState.set('loading');
    try {
      const ref = this.projectRef();
      // A PR that failed before its first import has no saved revision to review.
      const sources = this.pullRequests()?.pullRequests.filter(pr => pr.state === 'OPEN' && pr.files.length > 0) ?? [];
      const groups = await Promise.all([
        ...(this.snapshot() ? [this.reviewApi.listChangeReviews({ ref, commitSha: this.snapshot()!.sourceCommitSha })] : []),
        ...sources.map(async pr => (await this.reviewApi.listChangeReviews({ ref, commitSha: pr.headSha, pullRequest: pr.number, sourceRepository: pr.repositoryId })).map(review => ({ ...review, changePath: `pr:${pr.repositoryId}:${pr.number}:${review.changePath}` }))),
      ]);
      const reviews = groups.flat();
      if (generation === this.generation && request === this.reviewRequest) {
        this.reviews.set(reviews); this.reviewsState.set('ready');
      }
    } catch (error) {
      if (generation === this.generation && request === this.reviewRequest && !await this.denyAccess(error, generation)) this.reviewsState.set('error');
    }
  }

  protected async loadRequesters(generation = this.generation): Promise<void> {
    this.requestersState.set('loading');
    try {
      const requesters = await this.reviewApi.listChangeRequesters({ ref: this.projectRef() });
      if (generation !== this.generation) return;
      this.changeRequesters.set(new Map(requesters.map(item => [item.change, item]))); this.requestersState.set('ready');
    } catch {
      if (generation === this.generation) this.requestersState.set('error');
    }
  }

  /** Sets or, with null, clears who a change was requested by (SP-RV-0052). */
  protected async saveRequester(name: string, person: MentionRecipientDto | null): Promise<void> {
    const generation = this.generation, change = changeName(name);
    this.requesterSaveError.set('');
    try {
      const saved = await this.reviewApi.setChangeRequester({ ref: this.projectRef(), idempotencyKey: crypto.randomUUID(),
        setChangeRequesterRequest: person ? { change, requester: person.subject } : { change } });
      if (generation !== this.generation) return;
      this.changeRequesters.update(map => { const next = new Map(map); if (saved.requester) next.set(change, saved); else next.delete(change); return next; });
    } catch {
      if (generation === this.generation) this.requesterSaveError.set('The requester could not be saved. Try again.');
    }
  }

  /** The picker's view of a saved requester; it has no username to show. */
  protected requesterPerson(name: string): MentionRecipientDto | null {
    const requester = this.requesterOf(name)?.requester;
    return requester ? { subject: requester.subject, displayName: requester.displayName, username: '' } : null;
  }

  protected async loadBaselineReviews(): Promise<void> {
    const commitSha = this.snapshot()?.sourceCommitSha;
    if (!commitSha) return;
    const generation = this.generation;
    const request = ++this.baselineRequest;
    this.baselineReviewsState.set('loading');
    try {
      const reviews = await this.reviewApi.listBaselineReviews({ ref: this.projectRef(), commitSha });
      if (generation === this.generation && request === this.baselineRequest) { this.baselineReviews.set(reviews); this.baselineReviewsState.set('ready'); }
    } catch (error) {
      // SP-RV-0029: an empty list would read as "Not reviewed" everywhere, so failure keeps its own state.
      if (generation === this.generation && request === this.baselineRequest && !await this.denyAccess(error, generation)) { this.baselineReviews.set([]); this.baselineReviewsState.set('error'); }
    }
  }

  /** Summed counts of the capabilities that have review data; undefined when none has. */
  protected countsOf(items: readonly { capability: string }[]): ReviewCounts | undefined {
    const reviews = items.flatMap(item => this.baselineByCapability().get(item.capability) ?? []);
    return reviews.length ? sumCounts(reviews) : undefined;
  }

  private matchesReview(capability: string, filter: 'ALL' | 'NEEDS_DECISION' | 'BLOCKED' | 'APPROVED'): boolean {
    const review = this.baselineByCapability().get(capability);
    if (filter === 'ALL' || this.baselineReviewsState() !== 'ready') return true;
    if (!review) return false;
    return filter === 'NEEDS_DECISION' ? review.pending > 0 : filter === 'BLOCKED' ? review.rejected + review.changesRequested > 0 : reviewRollup(review) === 'APPROVED';
  }

  protected requirementShown(heading: string): boolean {
    const filter = this.requirementFilter();
    return filter === 'ALL' || this.baselineRequirement(heading)?.decision === filter;
  }

  protected async loadBaselineHistory(): Promise<void> {
    const review = this.baselineReview();
    const commitSha = this.snapshot()?.sourceCommitSha;
    if (!review || !commitSha) return;
    const generation = this.generation;
    this.baselineHistoryState.set('loading');
    try {
      const events = await this.reviewApi.listChangeDecisionHistory({ ref: this.projectRef(), commitSha, changePath: review.changePath });
      if (generation === this.generation && this.baselineReview()?.changePath === review.changePath) { this.baselineHistory.set(events); this.baselineHistoryState.set('ready'); }
    } catch (error) {
      if (generation === this.generation && !await this.denyAccess(error, generation)) this.baselineHistoryState.set('error');
    }
  }

  protected async loadBaselineThreads(): Promise<void> {
    const review = this.baselineReview();
    const commitSha = this.snapshot()?.sourceCommitSha;
    if (!review || !commitSha) return;
    const generation = this.generation;
    const request = ++this.baselineThreadsRequest;
    this.baselineThreadsError.set('');
    try {
      const threads = await this.commentApi.listChangeRequestThreads({ ref: this.projectRef(), commitSha, changePath: review.changePath });
      if (generation === this.generation && request === this.baselineThreadsRequest) this.baselineThreads.set(threads);
    } catch (error) {
      if (generation === this.generation && request === this.baselineThreadsRequest && !await this.denyAccess(error, generation)) this.baselineThreadsError.set('Threads are unavailable.');
    }
  }

  protected async loadRequirementVersions(): Promise<void> {
    const heading = this.selectedRequirement(), file = this.selectedFile(), commitSha = this.viewSnapshot()?.sourceCommitSha, pr = this.selectedPr();
    // An archived change shows its requirement's baseline history; its own delta has no versions (SP-RV-0043).
    const capability = file?.archived ? /\/specs\/(.+)\/spec\.md$/.exec(file.path)?.[1] : undefined;
    const path = capability ? `specs/${capability}/spec.md` : file?.path;
    if (!heading || !path || !commitSha) return;
    const generation = this.generation;
    const request = ++this.versionsRequest;
    try {
      const versions = await this.reviewApi.listRequirementVersions({ ref: this.projectRef(), commitSha, path, requirement: heading, pullRequest: pr?.number, sourceRepository: pr?.repositoryId });
      if (generation === this.generation && request === this.versionsRequest) this.requirementVersions.set(versions);
    } catch {
      // Without versions the page still works; comparisons then say the earlier text is not saved (SP-RV-0042).
      if (generation === this.generation && request === this.versionsRequest) this.requirementVersions.set([]);
    }
  }

  protected openRequirement(heading: string, selection: RequirementSelection | null = null): void {
    this.selectedRequirement.set(heading); this.requirementSelection.set(selection); this.decisionError.set(''); this.pageQuote.set(null);
    this.syncRequirementUrl(true);
    document.scrollingElement?.scrollTo?.({ top: 0 });
    this.detail()?.nativeElement.scrollTo?.({ top: 0 });
  }

  /** A requirement page's previous or next step; only change rows carry a path. */
  protected stepRequirement(item: { heading: string; path?: string }): void {
    if (item.path) this.openChangeRequirement({ path: item.path, heading: item.heading }); else this.openRequirement(item.heading);
  }

  /** A change requirement selected in the comparison list or thread drawer (SP-RV-0043, SP-C-0008). */
  protected openChangeRequirement(target: { path: string; heading: string; thread?: string }): void {
    const file = this.selectedFiles().find(item => item.path === target.path);
    if (file && file !== this.selectedFile()) { this.selectedFile.set(file); this.syncSpecUrl(file); }
    this.openRequirement(target.heading, target.thread ? { thread: target.thread } : null);
  }

  protected retryRequirementPage(): void {
    if (this.requirementPage()?.change) { void this.loadHistory(); void this.loadThreads(); } else { void this.loadBaselineHistory(); void this.loadBaselineThreads(); }
  }

  protected closeRequirement(): void { this.selectedRequirement.set(null); this.requirementSelection.set(null); this.syncRequirementUrl(true); }

  protected selectInRequirement(selection: RequirementSelection | null): void { this.requirementSelection.set(selection); this.focusedMessage.set(null); this.syncRequirementUrl(false); }

  private syncRequirementUrl(push: boolean): void {
    const url = new URL(window.location.href);
    const selection = this.requirementSelection();
    const values: Record<string, string | undefined> = { requirement: this.selectedRequirement() ?? undefined, thread: selection?.thread, version: selection?.version?.toString(), message: this.focusedMessage() ?? undefined };
    for (const [name, value] of Object.entries(values)) { if (value !== undefined) url.searchParams.set(name, value); else url.searchParams.delete(name); }
    if (push) window.history.pushState(null, '', url); else window.history.replaceState(null, '', url);
  }

  /** The baseline review entry of a rendered requirement, matched on its heading. */
  protected baselineRequirement(heading: string): RequirementReviewDto | undefined {
    return this.baselineReview()?.requirements.find(item => item.requirement === heading);
  }

  protected async loadHistory(): Promise<void> {
    const change = this.activeChanges().find(item => item.key === this.selectedChange());
    const commitSha = change?.pr?.headSha ?? this.snapshot()?.sourceCommitSha;
    if (!change || !commitSha) return;
    const generation = this.generation;
    const request = ++this.historyRequest;
    this.historyState.set('loading');
    try {
      const events = await this.reviewApi.listChangeDecisionHistory({ ref: this.projectRef(), commitSha, changePath: change.path, pullRequest: change.pr?.number, sourceRepository: change.pr?.repositoryId });
      if (generation === this.generation && request === this.historyRequest) { this.history.set(events); this.historyState.set('ready'); }
    } catch (error) {
      if (generation === this.generation && request === this.historyRequest && !await this.denyAccess(error, generation)) this.historyState.set('error');
    }
  }

  protected async loadThreads(): Promise<void> {
    const change = this.activeChanges().find(item => item.key === this.selectedChange());
    const commitSha = change?.pr?.headSha ?? this.snapshot()?.sourceCommitSha;
    if (!change || !commitSha) return;
    const generation = this.generation;
    const request = ++this.threadsRequest;
    try {
      const threads = await this.commentApi.listChangeRequestThreads({ ref: this.projectRef(), commitSha, changePath: change.path, pullRequest: change.pr?.number, sourceRepository: change.pr?.repositoryId });
      if (generation === this.generation && request === this.threadsRequest) this.threads.set(threads);
    } catch (error) {
      if (generation === this.generation && request === this.threadsRequest && !await this.denyAccess(error, generation)) this.threadError.set('Change requests are unavailable.');
    }
  }

  protected replyToThread(thread: ChangeRequestThreadDto, body: string, mentions?: MentionRequest[]): Promise<void> {
    return this.writeThread(thread, 'The reply could not be saved. Try again.', (scope) =>
      this.commentApi.replyToChangeRequestThread({ ...scope, replyToChangeRequestThreadRequest: { body, ...mentions?.length ? { mentions } : {} } }));
  }

  protected async startDiscussion(requirement: RequirementReviewDto, body: string, mentions?: MentionRequest[]): Promise<void> {
    const snapshot = this.viewSnapshot();
    if (!snapshot || this.threadSaving()) return;
    const generation = this.generation;
    const key = this.selectedChange();
    const source = this.selectedPr();
    this.threadSaving.set(true); this.threadError.set('');
    try {
      const created = await this.commentApi.startDiscussionThread({ ref: this.projectRef(), commitSha: snapshot.sourceCommitSha, idempotencyKey: crypto.randomUUID(), pullRequest: source?.number, sourceRepository: source?.repositoryId,
        startDiscussionThreadRequest: { path: requirement.path, requirement: requirement.requirement, body, ...mentions?.length ? { mentions } : {} } });
      if (generation === this.generation && created.path.startsWith('specs/')) {
        this.baselineThreads.update(threads => [created, ...(threads ?? [])]);
        if (this.selectedRequirement() === created.requirement) this.selectInRequirement({ thread: created.ref });
      } else if (generation === this.generation && key === this.selectedChange()) {
        this.threads.update(threads => [created, ...(threads ?? [])]);
        if (this.selectedRequirement() === created.requirement) this.selectInRequirement({ thread: created.ref });
      }
    } catch (error) {
      // The baseline requirement page shows the baseline thread error, a change page the change's (SP-C-0011).
      const failed = requirement.path.startsWith('specs/') ? this.baselineThreadsError : this.threadError;
      if (generation === this.generation && key === this.selectedChange() && !await this.denyAccess(error, generation)) failed.set('The discussion could not be started. Try again.');
    } finally {
      if (generation === this.generation) this.threadSaving.set(false);
    }
  }

  protected setThreadStatus(thread: ChangeRequestThreadDto, status: UpdateChangeRequestThreadStatusRequestStatusEnum): Promise<void> {
    return this.writeThread(thread, 'The status could not be changed. Reload and try again.', (scope) =>
      this.commentApi.updateChangeRequestThreadStatus({ ...scope, updateChangeRequestThreadStatusRequest: { status } }));
  }

  private async writeThread(thread: ChangeRequestThreadDto, failure: string,
    call: (scope: { ref: string; commitSha: string; thread: string; idempotencyKey: string; pullRequest?: number; sourceRepository?: number }) => Promise<ChangeRequestThreadDto>): Promise<void> {
    const snapshot = this.viewSnapshot();
    if (!snapshot || this.threadSaving()) return;
    const generation = this.generation;
    const key = this.selectedChange();
    const source = this.selectedPr();
    this.threadSaving.set(true); this.threadError.set('');
    try {
      const updated = await call({ ref: this.projectRef(), commitSha: snapshot.sourceCommitSha, thread: thread.ref, idempotencyKey: crypto.randomUUID(), pullRequest: source?.number, sourceRepository: source?.repositoryId });
      const target = updated.path.startsWith('specs/') ? this.baselineThreads : key === this.selectedChange() ? this.threads : null;
      if (generation === this.generation && target) target.update(threads => threads && threads.map(item => item.ref === updated.ref ? updated : item));
    } catch (error) {
      if (generation === this.generation && key === this.selectedChange() && !await this.denyAccess(error, generation)) this.threadError.set(failure);
    } finally {
      if (generation === this.generation) this.threadSaving.set(false);
    }
  }

  protected async recordDecision(requirement: RequirementReviewDto, decision: RecordRequirementDecisionRequestDecisionEnum, reason?: string, quote?: string, suggestion?: string, mentions?: MentionRequest[], requester?: string): Promise<void> {
    // SP-RV-0024: baseline decisions are recorded on the default-branch snapshot, never on a PR source.
    const baseline = requirement.path.startsWith('specs/');
    const snapshot = baseline ? this.snapshot() : this.viewSnapshot();
    if (!snapshot || this.decisionSaving()) return;
    const generation = this.generation;
    const source = baseline ? null : this.selectedPr();
    const currentSource = () => baseline ? this.snapshot()?.sourceCommitSha === snapshot.sourceCommitSha
      : this.viewSnapshot()?.sourceCommitSha === snapshot.sourceCommitSha && this.selectedPr()?.number === source?.number && this.selectedPr()?.repositoryId === source?.repositoryId;
    this.decisionSaving.set(true); this.decisionError.set('');
    try {
      const updated = await this.reviewApi.recordRequirementDecision({ ref: this.projectRef(), commitSha: snapshot.sourceCommitSha, pullRequest: source?.number, sourceRepository: source?.repositoryId, idempotencyKey: crypto.randomUUID(),
        recordRequirementDecisionRequest: { path: requirement.path, requirement: requirement.requirement, decision, reason, quote, suggestion, ...mentions?.length ? { mentions } : {}, ...requester ? { requester } : {} } });
      if (generation === this.generation && currentSource()) {
        const pr = source;
        const changePath = pr ? `pr:${pr.repositoryId}:${pr.number}:${updated.changePath}` : updated.changePath;
        const wasApproved = pr ? prFullyApproved(this.reviews(), pr) : true;
        (baseline ? this.baselineReviews : this.reviews).update(reviews => reviews.map(review => review.changePath === changePath ? { ...updated, changePath } : review));
        if (pr && !wasApproved && prFullyApproved(this.reviews(), pr)) {
          this.approvalNotice.set({ key: approvalKey(pr), number: pr.number }); this.approvalSending.set(approvalKey(pr));
        }
        const saved = updated.requirements.find(item => item.path === requirement.path && item.requirement === requirement.requirement);
        if (saved?.decidedBy && saved.decidedAt) {
          // Prepend the returned event instead of refetching the whole trail.
          (baseline ? this.baselineHistory : this.history).update(events => events && [{ path: saved.path, requirement: saved.requirement, decision: decision, reason: saved.reason, current: true, contentVersion: saved.contentVersion, decidedBy: saved.decidedBy!, decidedAt: saved.decidedAt!,
            previousDecision: events.find(event => event.path === saved.path && event.requirement === saved.requirement)?.decision }, ...events]);
        }
        void this.afterDecision(requirement.requirement, decision, saved?.contentVersion, baseline);
      }
    } catch (error) {
      if (generation === this.generation && currentSource() && !await this.denyAccess(error, generation)) {
        console.error('Recording requirement decision failed', error);
        const reason = await serverDetail(error);
        this.decisionError.set(`The decision could not be saved${reason ? `: ${reason}` : ''}. Your previous decision is unchanged. Try again.`);
      }
    } finally {
      if (generation === this.generation) this.decisionSaving.set(false);
    }
  }

  /** Reads the GitHub approval outcome of {@code pr}'s saved head; the status is supplementary, so a failed read shows nothing (SP-RV-0059). */
  private async loadApproval(pr: ChangePullRequestDto | null): Promise<void> {
    const request = ++this.approvalRequest;
    if (!pr) { this.approvalStatus.set(null); return; }
    try {
      const approval = await this.reviewApi.getPullRequestApproval({ ref: this.projectRef(), commitSha: pr.headSha, pullRequest: pr.number, sourceRepository: pr.repositoryId });
      if (request === this.approvalRequest) this.approvalStatus.set({ key: approvalKey(pr), status: approval.status });
    } catch {
      if (request === this.approvalRequest) this.approvalStatus.set(null);
    }
  }

  protected dismissApprovalNotice(): void {
    this.approvalNotice.set(null);
    void this.loadApproval(this.selectedPr());
  }

  protected backToChanges(): void {
    this.approvalNotice.set(null);
    this.closeFiles();
    this.sectionChange.emit('changes');
  }

  /** Refreshes threads and versions after a decision and shows the result in the requirement page's side panel (SP-RV-0041). */
  private async afterDecision(heading: string, decision: RecordRequirementDecisionRequestDecisionEnum, version: number | undefined, baseline: boolean): Promise<void> {
    const onPage = this.selectedRequirement() === heading;
    if (onPage) void this.loadRequirementVersions();
    if (decision !== 'CHANGES_REQUESTED') { if (onPage && this.requirementSelection()?.draft && version) this.selectInRequirement({ version }); return; }
    await (baseline ? this.loadBaselineThreads() : this.loadThreads());
    const mine = ((baseline ? this.baselineThreads() : this.threads()) ?? []).filter(thread => thread.requirement === heading && thread.requestedBy.subject === this.viewerSubject())
      .sort((a, b) => b.requestedAt.getTime() - a.requestedAt.getTime())[0];
    if (onPage && mine && this.selectedRequirement() === heading) this.selectInRequirement({ thread: mine.ref });
  }

  protected openChange(change: { path: string; files: readonly OpenSpecSnapshotFileDto[]; pr?: ChangePullRequestDto }, initial = change.files.find(file => deltaSpecPath.test(file.path))): void {
    this.comparisonHeading.set(null); this.selectedPr.set(change.pr ?? null); this.openFiles(change.files, initial); this.selectedChange.set(change.pr ? `pr:${change.pr.repositoryId}:${change.pr.number}:${change.path}` : change.path);
  }

  protected selectSpecFile(file: OpenSpecSnapshotFileDto): void { this.comparisonHeading.set(null); this.selectedRequirement.set(null); this.requirementSelection.set(null); this.selectedFile.set(file); this.sourceMode.set(false); this.expandedRequirements.set(new Set()); this.syncSpecUrl(file); }

  protected openFiles(files: readonly OpenSpecSnapshotFileDto[], initial = files[0]): void {
    this.selectedRequirement.set(null); this.requirementSelection.set(null);
    this.selectedFiles.set(files); this.selectedFile.set(initial ?? null); this.sourceMode.set(false); this.expandedRequirements.set(new Set());
    this.syncSpecUrl(initial ?? null);
  }

  protected toggleRequirement(key: string): void { this.expandedRequirements.update(value => { const next = new Set(value); if (next.has(key)) next.delete(key); else next.add(key); return next; }); }
  protected requirementCollapsed(index: number, id: string, title: string): boolean { return !this.expandedRequirements().has(`${index}:${id || title}`); }
  // Same state as a bookmark restore, so the comparison shows without a refresh.
  protected openRelatedChange(change: { path: string; files: readonly OpenSpecSnapshotFileDto[]; pr?: ChangePullRequestDto }): void {
    const capability = this.specCapability();
    this.openChange(change, change.files.find(file => capability && file.path.endsWith(`/specs/${capability}/spec.md`)));
  }
  protected showArchive(): void { this.sectionChange.emit('archive'); }
  private relatedSpecChanges<T extends { path: string; name: string; files: readonly OpenSpecSnapshotFileDto[] }>(changes: readonly T[]): readonly T[] {
    const capability = this.specCapability();
    return capability ? changes.filter(change => change.files.some(file => file.path.endsWith(`/specs/${capability}/spec.md`))) : [];
  }

  protected closeFiles(updateUrl = true): void { this.comparisonHeading.set(null); this.selectedRequirement.set(null); this.requirementSelection.set(null); this.selectedFiles.set([]); this.selectedFile.set(null); this.selectedChange.set(null); this.selectedPr.set(null); this.decisionError.set(''); this.sourceMode.set(false); this.expandedRequirements.set(new Set()); if (updateUrl) this.syncSpecUrl(null); }

  private syncSpecUrl(file: OpenSpecSnapshotFileDto | null): void {
    const url = new URL(window.location.href);
    const specPath = file && /(?:^|\/)specs\/.+\/spec\.md$/.test(file.path) ? file.path : null;
    if (specPath) url.searchParams.set('spec', specPath); else url.searchParams.delete('spec');
    for (const name of ['requirement', 'thread', 'version', 'message']) url.searchParams.delete(name);
    const pr = specPath ? this.selectedPr() : null;
    for (const [name, value] of Object.entries({ pr: pr?.number, head: pr?.headSha, repository: pr?.repositoryId })) {
      if (value !== undefined) url.searchParams.set(name, String(value)); else url.searchParams.delete(name);
    }
    window.history.pushState(null, '', url);
  }

  private restoreSelectedSpec(): void {
    const params = new URLSearchParams(window.location.search);
    const path = params.get('spec');
    const pr = params.has('pr') ? this.pullRequests()?.pullRequests.find(item => String(item.number) === params.get('pr') && item.headSha === params.get('head') && String(item.repositoryId) === params.get('repository')) : undefined;
    if (params.has('pr') && !pr) { this.closeFiles(false); return; }
    const file = path && /(?:^|\/)specs\/.+\/spec\.md$/.test(path) ? (pr?.files ?? this.snapshot()?.files)?.find(item => item.path === path) : undefined;
    if (!file) { this.closeFiles(false); return; }
    const change = [...this.activeChanges(), ...this.archivedChanges().map(item => ({ ...item, key: item.path, pr: undefined }))].find(item => item.pr === pr && file.path.startsWith(`${item.path}/`));
    this.selectedFiles.set(change?.files ?? [file]); this.selectedFile.set(file); this.selectedPr.set(pr ?? null); this.selectedChange.set(change?.key ?? null); this.sourceMode.set(false); this.expandedRequirements.set(new Set());
    const pageable = (!pr && file.path.startsWith('specs/')) || (deltaSpecPath.test(file.path) && !!change);
    const heading = pageable ? params.get('requirement') : null;
    const version = Number(params.get('version'));
    this.selectedRequirement.set(heading);
    this.requirementSelection.set(heading && params.get('thread') ? { thread: params.get('thread')! } : heading && version > 0 ? { version } : null);
    this.focusedMessage.set(heading && params.get('thread') ? params.get('message') : null);
  }
}
