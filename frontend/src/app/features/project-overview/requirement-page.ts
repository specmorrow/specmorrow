import { Component, DestroyRef, ElementRef, afterEveryRender, computed, effect, inject, input, output, signal, untracked } from '@angular/core';
import { DatePipe, LowerCasePipe, NgTemplateOutlet } from '@angular/common';
import type { ChangeRequestThreadDto, DecisionEventDto, RecordRequirementDecisionRequestDecisionEnum, RequirementReviewDto, RequirementVersionDto } from '@core/api/generated';
import { Alert } from '@shared/ui/alert/alert';
import { DsButton } from '@shared/ui/button/button';
import { DsInput } from '@shared/ui/text-field/text-field';
import { Badge } from '@shared/ui/badge/badge';
import { Tabs, type Tab } from '@shared/ui/tabs/tabs';
import { Avatars } from '@shared/ui/avatars/avatars';
import { VersionsPanel, type ArchivedVersion } from '@shared/ui/versions-panel/versions-panel';
import { ChangeRequestThread, type ThreadReply, type ThreadStatusChange } from './change-request-thread';
import { RequirementDecisionPanel, type ActivityState, type DecisionChoice } from './requirement-decision-panel';
import { MentionField } from './mention-field';
import { mentionRequests, type DraftMention, type MessageDraft } from './mention-text';
import { inlineMarkdown, scenarioHtml, type SpecRequirement } from './spec-markdown';
import { requirementSections, scenarioChanges, type RequirementSection } from './spec-diff';
import { Dialog } from '@shared/ui/dialog/dialog';
import { TextDiff, type TextDiffView } from '@shared/ui/text-diff/text-diff';
import { SegmentedControl, type SegmentedOption } from '@shared/ui/segmented-control/segmented-control';
import { Loading } from '@shared/ui/spinner/loading';
import { Skeleton } from '@shared/ui/skeleton/skeleton';
import { installRequirementMotion } from './requirement-motion';

/** What the side panel shows; thread and version are kept in the URL (SP-RV-0040), drafts are not. */
/** An open or archived change whose delta spec touches the requirement (SP-RV-0045). */
/** A neighbouring requirement; a change requirement carries its delta spec path because headings repeat across specs. */
export type RequirementStep = SpecRequirement & { path?: string };
export interface RequirementChange { key: string; name: string; applied: boolean; operation: string; date?: string; pr?: number; }
export interface RequirementSelection { thread?: string; version?: number; draft?: 'CHANGES_REQUESTED' | 'REJECTED' | 'DISCUSSION'; }
type RequirementTab = 'requirement' | 'discussions' | 'versions' | 'changes';
interface VersionGroup { version: number; current: boolean; outcome?: DecisionEventDto['decision']; events: DecisionEventDto[]; }

/** One requirement: header with outcome and decision controls, its side panel as tabs (SP-RV-0037 to SP-RV-0042, SP-RV-0051). */
@Component({
  selector: 'app-requirement-page',
  standalone: true,
  imports: [DatePipe, LowerCasePipe, NgTemplateOutlet, Alert, DsButton, DsInput, Badge, Avatars, Tabs, VersionsPanel, Dialog, SegmentedControl, TextDiff, ChangeRequestThread, RequirementDecisionPanel, MentionField, Loading, Skeleton],
  templateUrl: './requirement-page.html',
  styleUrls: ['./requirement-page.css', './comparison-diff.css', './requirement-versions.css', './discussion-panel.css'],
})
export class RequirementPage {
  readonly specName = input.required<string>();
  /** The rendered requirement, or null when the heading is not in this snapshot's spec. */
  readonly requirement = input.required<SpecRequirement | null>();
  readonly heading = input.required<string>();
  readonly review = input<RequirementReviewDto | undefined>(undefined);
  readonly position = input(0);
  readonly total = input(0);
  readonly previous = input<RequirementStep | null>(null);
  readonly next = input<RequirementStep | null>(null);
  /** A change requirement's delta spec, and the operation of every requirement of its change in list order (SP-RV-0043). */
  readonly spec = input<string | null>(null);
  readonly strip = input<readonly string[]>([]);
  readonly events = input<readonly DecisionEventDto[] | null>(null);
  readonly eventsState = input<ActivityState>('idle');
  readonly threads = input<readonly ChangeRequestThreadDto[] | null>(null);
  readonly threadsError = input('');
  readonly versions = input<readonly RequirementVersionDto[] | null>(null);
  /** Snapshot the page reads, shown on top of the versions panel like the spec page's. */
  readonly baselineHash = input('');
  readonly importedAt = input('');
  readonly selection = input<RequirementSelection | null>(null);
  readonly changes = input<readonly RequirementChange[]>([]);
  /** Change requirements (SP-RV-0043): the operation label, the projected comparison in place of the text, and no change list. */
  readonly operation = input<string | null>(null);
  /** A passage or scenario quoted in the projected comparison; it starts a Request change draft. */
  readonly incomingQuote = input<{ text: string } | null>(null);
  readonly canDecide = input(true);
  readonly viewerName = input('');
  readonly viewerSubject = input('');
  readonly saving = input(false);
  readonly threadSaving = input(false);
  readonly back = output<void>();
  readonly open = output<RequirementStep>();
  readonly selectionChange = output<RequirementSelection | null>();
  readonly decision = output<DecisionChoice>();
  readonly reply = output<ThreadReply>();
  readonly statusChange = output<ThreadStatusChange>();
  readonly discuss = output<MessageDraft>();
  /** A message opened from My reviews, marked in its thread (SP-RV-0016). */
  readonly focusMessage = input<string | null>(null);
  readonly retry = output<void>();
  readonly changeOpened = output<RequirementChange>();

  protected readonly labels: Readonly<Record<string, string>> = { PENDING: 'Needs a decision', APPROVED: 'Approved', REJECTED: 'Rejected', CHANGES_REQUESTED: 'Changes requested' };
  protected readonly tones: Readonly<Record<string, 'neutral' | 'added' | 'modified' | 'removed'>> = { PENDING: 'neutral', APPROVED: 'added', CHANGES_REQUESTED: 'modified', REJECTED: 'removed' };
  protected readonly operationLabels: Readonly<Record<string, string>> = { ADDED: 'Added', MODIFIED: 'Modified', REMOVED: 'Removed', RENAMED: 'Renamed' };
  protected readonly operationTones: Readonly<Record<string, 'added' | 'modified' | 'removed' | 'neutral'>> = { ADDED: 'added', MODIFIED: 'modified', REMOVED: 'removed', RENAMED: 'neutral' };
  protected readonly proposed = computed(() => this.changes().filter(change => !change.applied));
  protected readonly statusLabels: Readonly<Record<string, string>> = { OPEN: 'Open', ADDRESSED: 'Addressed', RESOLVED: 'Resolved' };
  protected readonly showResolved = signal(false);
  protected readonly showOlder = signal(false);
  protected readonly expanded = signal<ReadonlySet<number>>(new Set());
  protected readonly comparing = signal<number | null>(null);
  protected readonly renderMarkdown = scenarioHtml;
  protected readonly inline = inlineMarkdown;
  // Same setup as the change comparison's toolbar.
  protected readonly diffView = signal<TextDiffView>('split');
  protected readonly diffViews: SegmentedOption<TextDiffView>[] = [{ value: 'split', label: 'Side by side' }, { value: 'unified', label: 'Unified' }, { value: 'rendered', label: 'Rendered' }];
  protected readonly hideUnchanged = signal(true);
  /** The selected version against the one before it; null texts mean the earlier text is not saved. */
  protected readonly comparison = computed(() => {
    const version = this.comparing();
    if (version == null) return null;
    const texts = new Map((this.versions() ?? []).map(item => [item.contentVersion, item.text]));
    const before = texts.get(version - 1), after = texts.get(version);
    if (!before || !after) return { version, saved: false as const };
    // Split like the change comparison: the requirement text is diffed, scenarios are classified apart.
    const section = (text: string) => requirementSections(text)[0] ?? { body: text, scenarios: [] };
    const [old, next] = [section(before), section(after)];
    const scenarios = scenarioChanges(old as RequirementSection, next as RequirementSection);
    return { version, saved: true as const, before: old.body, after: next.body, scenarios: scenarios.filter(scenario => scenario.status !== 'UNCHANGED').map(scenario => ({ ...scenario, html: scenarioHtml(scenario.text) })), count: (status: string) => scenarios.filter(scenario => scenario.status === status).length };
  });
  protected readonly quote = signal('');
  protected readonly discussion = signal('');
  protected readonly discussionMentions = signal<DraftMention[]>([]);
  protected readonly maxBody = 2000;

  protected readonly currentVersion = computed(() => this.review()?.contentVersion ?? this.versions()?.find(item => item.current)?.contentVersion ?? 0);
  /** Unresolved threads of any version stay on top: an old request can still be open (SP-RV-0038). */
  protected readonly openThreads = computed(() => (this.threads() ?? []).filter(thread => thread.status !== 'RESOLVED'));
  protected readonly resolvedThreads = computed(() => (this.threads() ?? []).filter(thread => thread.status === 'RESOLVED'));
  protected readonly selectedThread = computed(() => { const ref = this.selection()?.thread; return ref ? (this.threads() ?? []).find(thread => thread.ref === ref) : undefined; });
  protected readonly groups = computed<VersionGroup[]>(() => {
    const byVersion = new Map<number, DecisionEventDto[]>();
    for (const event of this.events() ?? []) byVersion.set(event.contentVersion, [...(byVersion.get(event.contentVersion) ?? []), event]);
    // Versions without decisions too, so v1 onwards are listed (SP-RV-0035).
    for (const item of this.versions() ?? []) byVersion.set(item.contentVersion, byVersion.get(item.contentVersion) ?? []);
    const current = this.currentVersion();
    if (current) byVersion.set(current, byVersion.get(current) ?? []);
    return [...byVersion.entries()].sort(([a], [b]) => Number(b === current) - Number(a === current) || b - a).map(([version, events]) => {
      const sorted = [...events].sort((a, b) => b.decidedAt.getTime() - a.decidedAt.getTime());
      return { version, current: version === current, outcome: sorted[0]?.decision, events: sorted };
    });
  });
  /** Changes that produced each version, with their Changes-section entry to open (SP-RV-0046); null while versions are not loaded. */
  protected readonly versionChanges = computed(() => {
    const versions = this.versions();
    if (!versions) return null;
    // Entries of PR changes are keyed `pr:<repository>:<number>:<path>`.
    const entry = (path: string) => this.changes().find(change => change.key === path || change.key.endsWith(':' + path));
    return new Map(versions.map(item => [item.contentVersion, item.changes.map(change => ({ ...change, entry: entry(change.path) }))]));
  });
  /** Commit that introduced a version's text when no change produced it (SP-RV-0048). */
  protected readonly versionCommits = computed(() => new Map((this.versions() ?? []).flatMap(item => item.commit ? [[item.contentVersion, item.commit] as const] : [])));
  protected readonly visibleGroups = computed(() => this.showOlder() ? this.groups() : this.groups().slice(0, 3));
  protected readonly groupByVersion = computed(() => new Map(this.groups().map(group => [group.version, group])));
  /** Versions as entries of the design-system versions panel: date and number, the change that wrote them (SP-RV-0039, SP-RV-0046). */
  protected readonly versionEntries = computed<ArchivedVersion[]>(() => this.visibleGroups().map(group => {
    const first = this.versionChanges()?.get(group.version)?.[0];
    const commit = this.versionCommits().get(group.version);
    const date = commit ? commit.committedAt.toISOString().slice(0, 10) : first?.entry?.date;
    return { id: String(group.version), date: date ?? 'Earlier text',
      name: first ? first.name : commit ? (commit.initial ? 'Initial version' : 'Edited directly') : 'No change found',
      action: first?.entry ? 'Open archived review →' : '' };
  }));
  /** The side panel as tabs (SP-RV-0051); a thread, version or draft selection opens its own tab. */
  protected readonly tab = signal<RequirementTab>('requirement');
  // Inside a change the page reviews its delta, so baseline versions and other open changes are left out.
  protected readonly tabs = computed<Tab[]>(() => [
    { id: 'requirement', label: 'Requirement' },
    { id: 'discussions', label: `Discussions ${this.openThreads().length}` },
    ...this.operation() ? [] : [{ id: 'versions', label: `Versions ${this.groups().length}` }, { id: 'changes', label: `Open changes ${this.proposed().length}` }],
  ]);
  /** Where the current text came from, for the status line (SP-RV-0038, SP-RV-0048). */
  protected readonly textOrigin = computed(() => {
    const version = this.currentVersion();
    const commit = this.versionCommits().get(version);
    const change = this.versionChanges()?.get(version)?.[0];
    if (!commit && !change) return '';
    const source = commit ? (commit.pullRequest ? `PR #${commit.pullRequest}` : commit.sha.slice(0, 7)) : '';
    const what = change ? change.name : commit?.initial ? 'initial version' : 'edited directly';
    return [commit ? `text since ${commit.committedAt.toISOString().slice(0, 10)}` : 'current text', source, what].filter(Boolean).join(' · ');
  });
  protected readonly olderCount = computed(() => Math.max(0, this.groups().length - 3));
  protected readonly versionDecisions = computed(() => {
    const version = this.selection()?.version;
    return version === undefined ? [] : (this.events() ?? []).filter(event => event.contentVersion === version);
  });
  protected readonly threadNumbers = computed(() => new Map((this.threads() ?? []).map((thread, index) => [thread.ref, index + 1])));
  /** The thread a change-request decision opened: same version and decider, nearest request time (SP-RV-0009). */
  protected readonly decisionThreads = computed(() => {
    const requests = (this.threads() ?? []).filter(thread => thread.kind !== 'DISCUSSION');
    return new Map((this.events() ?? []).filter(event => event.decision === 'CHANGES_REQUESTED').flatMap(event => {
      const distance = (thread: ChangeRequestThreadDto) => Math.abs(thread.requestedAt.getTime() - event.decidedAt.getTime());
      const match = requests.filter(thread => thread.contentVersion === event.contentVersion && thread.requestedBy.subject === event.decidedBy.subject)
        .sort((a, b) => distance(a) - distance(b))[0];
      return match ? [[event, match] as const] : [];
    }));
  });

  /** The thread opened by the current change request, linked from the status line instead of its reason (SP-RV-0038). */
  protected readonly currentThread = computed(() => {
    if (this.review()?.decision !== 'CHANGES_REQUESTED') return undefined;
    const latest = this.groups().find(group => group.current)?.events[0];
    return latest ? this.decisionThreads().get(latest) : undefined;
  });

  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);
  private returnTarget: HTMLElement | null = null;
  private focusDetail = false;

  protected choose(selection: RequirementSelection, event?: Event): void {
    this.returnTarget = (event?.currentTarget ?? this.element.nativeElement.ownerDocument.activeElement) as HTMLElement;
    this.focusDetail = true;
    this.selectionChange.emit(selection);
  }

  /** A selected thread or version opens in its list; selecting it again closes it (SP-RV-0051). */
  protected toggleThread(ref: string, event: Event): void { if (this.selection()?.thread === ref) this.clearSelection(); else this.choose({ thread: ref }, event); }
  protected toggleVersion(version: number, event: Event): void { if (this.selection()?.version === version) this.clearSelection(); else this.choose({ version }, event); }

  protected clearSelection(): void {
    this.selectionChange.emit(null);
    this.returnTarget?.focus();
    this.returnTarget = null;
  }

  constructor() {
    let motion: ReturnType<typeof installRequirementMotion> | undefined;
    afterEveryRender(() => {
      motion ??= installRequirementMotion(this.element.nativeElement);
      motion.refresh();
      if (this.focusDetail) {
        const detail = [...this.element.nativeElement.querySelectorAll<HTMLElement>('.requirement-selected-detail')].find(item => item.getClientRects().length);
        if (detail) { detail.focus({ preventScroll: true }); detail.scrollIntoView({ block: 'nearest' }); this.focusDetail = false; }
      }
    });
    inject(DestroyRef).onDestroy(() => motion?.destroy());
    // A new object per quote, so quoting the same passage twice still starts a draft.
    effect(() => { const quote = this.incomingQuote(); if (quote) untracked(() => this.useQuote(quote.text)); });
    // The current version opens expanded, and so does the version of whatever the URL selects.
    effect(() => {
      const keep = new Set([this.currentVersion()]);
      const selection = this.selection();
      const version = selection?.version ?? (selection?.thread ? this.selectedThread()?.contentVersion : undefined);
      if (version) keep.add(version);
      this.expanded.update(value => new Set([...value, ...keep]));
      if (version && this.groups().findIndex(group => group.version === version) >= 3) this.showOlder.set(true);
    });
    // Another requirement opens on the Requirement tab unless its selection names another tab.
    let shownHeading: string | undefined;
    effect(() => {
      const heading = this.heading();
      const selection = this.selection();
      if (!selection && heading === shownHeading) return;
      shownHeading = heading;
      untracked(() => this.tab.set(selection?.thread || selection?.draft === 'DISCUSSION' ? 'discussions' : selection?.version !== undefined && !this.operation() ? 'versions' : 'requirement'));
    });
    // A resolved thread opened from a URL stays listed when the member goes back.
    effect(() => { if (this.selectedThread()?.status === 'RESOLVED') this.showResolved.set(true); });
  }

  /** An entry opens the change that wrote it, else shows its decisions. */
  protected openVersion(entry: ArchivedVersion): void {
    const change = this.versionChanges()?.get(Number(entry.id))?.[0]?.entry;
    if (change) this.openChange(change);
    else this.toggle(Number(entry.id));
  }

  /** The change opens on this same page, so it starts on the Requirement tab. */
  protected openChange(change: RequirementChange): void {
    this.tab.set('requirement');
    this.changeOpened.emit(change);
  }

  protected toggle(version: number): void {
    this.expanded.update(value => { const next = new Set(value); if (next.has(version)) next.delete(version); else next.add(version); return next; });
  }

  protected approve(): void {
    const review = this.review();
    if (review && !this.saving()) this.decision.emit({ requirement: review, decision: 'APPROVED' });
  }

  protected draft(kind: RequirementSelection['draft']): void { this.choose({ draft: kind }); }

  protected preset(): RecordRequirementDecisionRequestDecisionEnum | null {
    const draft = this.selection()?.draft;
    return draft === 'CHANGES_REQUESTED' || draft === 'REJECTED' ? draft : null;
  }

  /** Captures a passage selected in the current text, to quote in a change request (SP-RV-0041). */
  protected captureQuote(): void {
    if (this.operation()) return;
    this.useQuote(window.getSelection()?.toString().replace(/\s+/g, ' ').trim() ?? '');
  }

  private useQuote(text: string): void {
    if (!text || !this.canDecide()) return;
    this.quote.set(text.slice(0, this.maxBody));
    if (this.selection()?.draft !== 'CHANGES_REQUESTED') this.choose({ draft: 'CHANGES_REQUESTED' });
  }

  protected submitDiscussion(event: Event): void {
    event.preventDefault();
    const body = this.discussion().trim();
    if (!body || this.threadSaving()) return;
    this.discuss.emit({ body, mentions: mentionRequests(this.discussion(), this.discussionMentions()) });
    this.discussion.set('');
    this.discussionMentions.set([]);
  }

  protected replies(thread: ChangeRequestThreadDto): number { return thread.messages.filter(message => message.kind === 'REPLY').length; }
}
