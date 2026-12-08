import { Component, computed, effect, ElementRef, input, output, signal, viewChild } from '@angular/core';
import { DatePipe, NgTemplateOutlet } from '@angular/common';
import type { ChangeRequestThreadDto, MentionRequest, ChangeReviewSummaryDto, DecisionEventDto, OpenSpecPriorSpecDto, OpenSpecSnapshotFileDto, RequirementReviewDto } from '@core/api/generated';
import { Alert } from '@shared/ui/alert/alert';
import { DsButton } from '@shared/ui/button/button';
import { DsInput } from '@shared/ui/text-field/text-field';
import { Badge } from '@shared/ui/badge/badge';
import { Panel } from '@shared/ui/panel/panel';
import { Stat, Stats } from '@shared/ui/stat/stat';
import { Tabs, type Tab } from '@shared/ui/tabs/tabs';
import { RequirementDecisionPanel, type ActivityState, type DecisionChoice } from './requirement-decision-panel';
import { MentionField } from './mention-field';
import { mentionRequests, type DraftMention } from './mention-text';
import { ChangeRequestThread, type ThreadReply, type ThreadStatusChange } from './change-request-thread';
import { inlineMarkdown, markdownBlocks, scenarioBlocks } from './spec-markdown';
import { deltaRequirements, lineDiff, priorVersion, requirementSections, sameDayPrior, scenarioChanges, type DeltaRequirement, type RequirementSection } from './spec-diff';
import { SegmentedControl } from '@shared/ui/segmented-control/segmented-control';
import { TextDiff } from '@shared/ui/text-diff/text-diff';
import { Loading } from '@shared/ui/spinner/loading';
import { Skeleton } from '@shared/ui/skeleton/skeleton';

/** The body of the proposal's `## Why` section, up to the next level-2 heading. */
function whySection(proposal: string): string {
  const lines = proposal.replace(/\r\n?/g, '\n').split('\n');
  const start = lines.findIndex(line => /^##\s+Why\s*$/.test(line));
  if (start < 0) return '';
  const next = lines.findIndex((line, index) => index > start && /^##\s/.test(line));
  return lines.slice(start + 1, next < 0 ? undefined : next).join('\n').trim();
}

const deltaSpec = /\/specs\/(.+)\/spec\.md$/;

/** Source lines of one requirement section, heading included, as the server stores it with a thread (SP-C-0010). */
function sectionSource(content: string, heading: string): string {
  const lines = content.replace(/\r\n?/g, '\n').split('\n');
  const start = lines.findIndex(line => /^ {0,3}###\s+Requirement:/i.test(line) && line.replace(/^ {0,3}###\s+Requirement:\s*/i, '').trim() === heading);
  if (start < 0) return '';
  // shortcut: ignores headings inside fenced code; RequirementAnchors handles fences, upgrade if a section embeds fenced headings.
  const end = lines.findIndex((line, index) => index > start && /^ {0,3}#{2,3}\s/.test(line));
  return lines.slice(start, end < 0 ? undefined : end).join('\n').trimEnd();
}

@Component({
  selector: 'app-change-comparison',
  standalone: true,
  imports: [DatePipe, NgTemplateOutlet, DsButton, Badge, Panel, RequirementDecisionPanel, ChangeRequestThread, SegmentedControl, Stat, Stats, DsInput, Tabs, Alert, TextDiff, MentionField, Loading, Skeleton],
  templateUrl: './change-comparison.html',
  styleUrls: ['./grouped-baseline.css', './change-comparison.css', './comparison-diff.css', './change-requests.css'],
})
export class ChangeComparison {
  readonly showBack = input(true);
  readonly name = input.required<string>();
  readonly files = input.required<readonly OpenSpecSnapshotFileDto[]>();
  readonly baseline = input<readonly OpenSpecSnapshotFileDto[]>([]);
  readonly selectedPath = input<string | null>(null);
  /** full: archived changes, all inline; list: requirements open their page; requirement: one requirement's comparison inside its page (SP-RV-0043). */
  /** `overview` shows the change's header, why and specs without its requirement list, for the detail column beside one. */
  readonly display = input<'full' | 'list' | 'overview' | 'requirement'>('full');
  readonly requirementOpened = output<{ path: string; heading: string; thread?: string }>();
  readonly quoted = output<string>();
  readonly scenarioRequest = output<string>();
  readonly markerSelected = output<string>();
  /** Requirement to select when the comparison opens from a requirement page's change list (SP-RV-0045). */
  readonly initialHeading = input<string | null>(null);
  readonly sourceCommitSha = input('');
  readonly syncedAt = input<Date | undefined>(undefined);
  readonly pullRequest = input<number | undefined>(undefined);
  readonly review = input<ChangeReviewSummaryDto | undefined>(undefined);
  readonly reviewsState = input<'loading' | 'ready' | 'error'>('loading');
  readonly saving = input(false);
  readonly error = input('');
  readonly archived = input(false);
  readonly earlierArchives = input<readonly (readonly OpenSpecSnapshotFileDto[])[]>([]);
  /** Other archives from the same day; their order is only used where the content proves it (see sameDayPrior). */
  readonly sameDayArchives = input<readonly (readonly OpenSpecSnapshotFileDto[])[]>([]);
  readonly laterArchives = input<readonly (readonly OpenSpecSnapshotFileDto[])[]>([]);
  /** Baselines saved from Git history for this archived change; preferred over reconstruction (SP-RV-0006). */
  readonly priorSpecs = input<readonly OpenSpecPriorSpecDto[] | null>(null);
  readonly back = output<void>();
  readonly specSelected = output<OpenSpecSnapshotFileDto>();
  readonly decision = output<DecisionChoice>();
  readonly retryReviews = output<void>();
  readonly history = input<readonly DecisionEventDto[] | null>(null);
  readonly historyState = input<ActivityState>('idle');
  readonly loadHistory = output<void>();
  readonly viewerName = input('');
  readonly canDecide = input(true);
  /** Change-request threads of this change, or null while they are not loaded (SP-C-0007, SP-C-0008). */
  readonly threads = input<readonly ChangeRequestThreadDto[] | null>(null);
  readonly viewerSubject = input('');
  readonly threadSaving = input(false);
  readonly threadError = input('');
  readonly reply = output<ThreadReply>();
  readonly threadStatus = output<ThreadStatusChange>();
  readonly startDiscussion = output<{ requirement: RequirementReviewDto; body: string; mentions?: MentionRequest[] }>();

  protected readonly decisionLabels: Readonly<Record<string, string>> = { PENDING: 'Pending review', APPROVED: 'Approved', REJECTED: 'Rejected', CHANGES_REQUESTED: 'Changes requested' };
  protected readonly decisionTones: Readonly<Record<string, 'neutral' | 'added' | 'modified' | 'removed'>> = { PENDING: 'neutral', APPROVED: 'added', CHANGES_REQUESTED: 'modified', REJECTED: 'removed' };
  protected readonly missingNotes: Readonly<Record<string, string>> = {
    'no-baseline': 'No matching baseline requirement was found in the current saved baseline.',
    'same-day': 'Changed by another change archived on the same day; the order of those changes is not recorded, so the prior text is not shown.',
    'before-archives': 'This requirement existed before the first archived change in this snapshot, so its prior text is not available.',
    'not-in-saved-baseline': 'This requirement was not in the baseline before this change.',
  };
  protected readonly letters: Readonly<Record<string, string>> = { ADDED: 'A', MODIFIED: 'M', REMOVED: 'R', RENAMED: 'N' };
  protected readonly mode = signal<'split' | 'unified' | 'rendered' | 'since'>('split');
  protected readonly hideUnchanged = signal(true);
  private readonly selectedHeading = signal<string | null>(null);
  protected readonly quote = signal('');
  protected readonly discussionDraft = signal('');
  protected readonly discussionMentions = signal<DraftMention[]>([]);
  protected readonly showRequests = signal(false);
  /** Null follows the default: Discussion when the requirement has threads, otherwise Decision. */
  protected readonly panelTab = signal<'discussion' | 'decision' | null>(null);
  private readonly expandedRef = signal<string | null>(null);
  private readonly drawerClose = viewChild<ElementRef<HTMLButtonElement>>('drawerClose');
  protected readonly requestFilter = signal<'OPEN' | 'ADDRESSED' | 'RESOLVED' | 'ALL'>('OPEN');
  protected readonly waitingOnMe = signal(false);
  protected readonly threadLabels: Readonly<Record<string, string>> = { OPEN: 'Open', ADDRESSED: 'Addressed', RESOLVED: 'Resolved' };

  protected readonly specs = computed(() => this.files().filter(file => deltaSpec.test(file.path)));
  protected readonly spec = computed(() => this.specs().find(file => file.path === this.selectedPath()) ?? this.specs()[0]);
  protected readonly specIndex = computed(() => this.specs().indexOf(this.spec()));
  protected readonly capability = computed(() => deltaSpec.exec(this.spec()?.path ?? '')?.[1] ?? '');
  protected readonly baselineFile = computed(() => this.baseline().find(file => file.path === `specs/${this.capability()}/spec.md`));
  protected readonly earlierSpecs = computed(() => this.capabilitySpecs(this.earlierArchives()));
  private readonly sameDaySpecs = computed(() => this.capabilitySpecs(this.sameDayArchives()));
  private readonly laterSpecs = computed(() => this.capabilitySpecs(this.laterArchives()));
  protected readonly hasSavedBaseline = computed(() => !!this.priorSpecs()?.some(prior => prior.available && prior.path === `specs/${this.capability()}/spec.md`));
  protected readonly baselineSections = computed(() => requirementSections(this.baselineFile()?.content ?? ''));
  protected readonly requirements = computed(() => deltaRequirements(this.spec()?.content ?? ''));
  protected readonly counts = computed(() => {
    const count = (operation: string) => this.requirements().filter(item => item.operation === operation).length;
    return { added: count('ADDED'), modified: count('MODIFIED') + count('RENAMED'), removed: count('REMOVED'), total: this.requirements().length };
  });
  protected readonly why = computed(() => {
    const proposal = this.files().find(file => file.path.endsWith('/proposal.md'))?.content ?? '';
    const section = whySection(proposal);
    return section ? markdownBlocks(section) : [];
  });

  protected readonly selected = computed(() => this.requirements().find(item => item.heading === this.selectedHeading()) ?? this.requirements()[0]);
  protected readonly comparison = computed(() => {
    const item = this.selected();
    if (!item) return null;
    const heading = item.from ?? item.heading;
    const prior = this.archived() ? this.archivedPrior(item, heading) : undefined;
    const baseline = this.archived() ? prior?.section : this.baselineSections().find(section => section.heading === heading);
    const before = item.operation === 'ADDED' ? undefined : baseline;
    const after = item.operation === 'REMOVED' ? undefined : item.operation === 'RENAMED' ? baseline : item.section;
    const diff = lineDiff(before?.body ?? '', after?.body ?? '');
    const missingBaseline = item.operation !== 'ADDED' && !baseline;
    // Explains the gap; same-day text is never used as "before" because it may come from a later change.
    const missingReason = !missingBaseline ? null : !this.archived() ? 'no-baseline' : prior?.saved ? 'not-in-saved-baseline' : prior?.unordered ? 'same-day' : 'before-archives';
    // Without prior text every scenario would look added, so no classification is shown.
    const scenarios = missingBaseline ? [] : scenarioChanges(before, after);
    return {
      item, before, after, diff, missingBaseline, missingReason, scenarios, fromSavedBaseline: !!prior?.saved,
      added: diff.filter(line => line.kind === 'added').length,
      removed: diff.filter(line => line.kind === 'removed').length,
      unchanged: item.operation === 'MODIFIED' && !missingBaseline && diff.every(line => line.kind === 'same') && scenarios.every(scenario => scenario.status === 'UNCHANGED'),
    };
  });
  // Same-day deltas go first when their order is proven; otherwise no before text is shown rather than a guess.
  private archivedPrior(item: DeltaRequirement, heading: string): { section?: RequirementSection; unordered?: true; saved?: true } {
    const saved = this.priorSpecs()?.find(prior => prior.path === `specs/${this.capability()}/spec.md`);
    if (saved?.available) return { section: requirementSections(saved.content ?? '').find(section => section.heading === heading), saved: true };
    const touches = (content: string) => deltaRequirements(content).filter(other => other.heading === heading || other.from === heading);
    const sameDay = this.sameDaySpecs().flatMap(touches);
    const ordered = sameDayPrior(item, sameDay, this.baselineSections().find(section => section.heading === heading), this.laterSpecs().some(content => touches(content).length > 0));
    if (!ordered) return { unordered: true };
    return ordered.first ? { section: priorVersion(this.earlierSpecs(), heading)?.section } : { section: ordered.section };
  }
  private capabilitySpecs(archives: readonly (readonly OpenSpecSnapshotFileDto[])[]): string[] {
    return archives.flatMap(files => files.find(file => file.path.endsWith(`/specs/${this.capability()}/spec.md`))?.content ?? []);
  }
  protected readonly visibleScenarios = computed(() => (this.comparison()?.scenarios ?? []).filter(scenario => scenario.status !== 'UNCHANGED'));
  protected readonly scenarioCount = (status: string) => (this.comparison()?.scenarios ?? []).filter(scenario => scenario.status === status).length;
  protected readonly rawDiff = computed(() => lineDiff(this.baselineFile()?.content ?? '', this.spec()?.content ?? ''));
  protected readonly rawCounts = computed(() => ({ added: this.rawDiff().filter(line => line.kind === 'added').length, removed: this.rawDiff().filter(line => line.kind === 'removed').length }));
  protected readonly anchor = computed(() => this.anchorFor(this.selected()));
  protected readonly specDecision = computed(() => {
    const anchors = this.review()?.requirements.filter(item => item.path === this.spec()?.path) ?? [];
    if (!anchors.length) return null;
    return anchors.every(item => item.decision === 'APPROVED') ? 'APPROVED' : anchors.some(item => item.decision === 'REJECTED') ? 'REJECTED' : anchors.some(item => item.decision === 'CHANGES_REQUESTED') ? 'CHANGES_REQUESTED' : 'PENDING';
  });

  protected anchorFor(item: DeltaRequirement | undefined): RequirementReviewDto | undefined {
    return item && this.review()?.requirements.find(anchor => anchor.path === this.spec()?.path && anchor.requirement === item.heading);
  }
  protected readonly threadCounts = computed(() => {
    const threads = this.threads() ?? [];
    const count = (status: string) => threads.filter(thread => thread.status === status).length;
    return { OPEN: count('OPEN'), ADDRESSED: count('ADDRESSED'), RESOLVED: count('RESOLVED') };
  });
  protected readonly listedThreads = computed(() => (this.threads() ?? []).filter(thread =>
    (this.requestFilter() === 'ALL' || thread.status === this.requestFilter()) && (!this.waitingOnMe() || this.waitsOn(thread))));
  /** The selected requirement's threads, unresolved first. */
  protected readonly selectedThreads = computed(() => {
    const item = this.selected();
    const own = (this.threads() ?? []).filter(thread => thread.path === this.spec()?.path && thread.requirement === item?.heading);
    return [...own.filter(thread => thread.status !== 'RESOLVED'), ...own.filter(thread => thread.status === 'RESOLVED')];
  });
  protected readonly activeTab = computed(() => this.panelTab() ?? (this.selectedThreads().length ? 'discussion' : 'decision'));
  protected readonly expandedThread = computed(() => {
    const threads = this.selectedThreads();
    return threads.find(thread => thread.ref === this.expandedRef()) ?? threads.find(thread => thread.status !== 'RESOLVED') ?? null;
  });
  protected readonly openThreads = computed(() => this.selectedThreads().filter(thread => thread.status !== 'RESOLVED'));
  protected readonly panelTabs = computed<Tab[]>(() => {
    const decision = this.anchor()?.decision;
    return [
      { id: 'discussion', label: `Discussion · ${this.openThreads().length}` },
      { id: 'decision', label: decision ? `Decision · ${this.decisionLabels[decision]}` : 'Decision' },
    ];
  });
  protected readonly resolvedThreads = computed(() => this.selectedThreads().filter(thread => thread.status === 'RESOLVED'));
  /** Thread to compare against in the "Since request" view: the expanded one, else the first outdated one (SP-C-0010). */
  protected readonly sinceThread = computed(() => {
    const usable = (thread: ChangeRequestThreadDto | null | undefined) => thread?.outdated && thread.requestedText ? thread : null;
    return usable(this.expandedThread()) ?? this.openThreads().find(thread => usable(thread)) ?? null;
  });
  protected readonly viewMode = computed(() => this.mode() === 'since' && !this.sinceThread() ? 'split' : this.mode());
  protected readonly modeOptions = computed(() => [
    { value: 'split' as const, label: 'Side by side' }, { value: 'unified' as const, label: 'Unified' }, { value: 'rendered' as const, label: 'Rendered' },
    ...(!this.archived() && this.sinceThread() ? [{ value: 'since' as const, label: 'Since request' }] : []),
  ]);
  protected readonly requestFilterOptions = [
    { value: 'OPEN' as const, label: 'Open' }, { value: 'ADDRESSED' as const, label: 'Addressed' }, { value: 'RESOLVED' as const, label: 'Resolved' }, { value: 'ALL' as const, label: 'All' },
  ];
  protected readonly sinceText = computed(() => { const thread = this.sinceThread(); return thread ? sectionSource(this.spec()?.content ?? '', thread.requirement) : ''; });
  protected readonly inline = inlineMarkdown;
  protected readonly renderScenario = (markdown: string) => scenarioBlocks(markdown).map(block => block.html).join('');
  protected readonly renderMarkdown = (markdown: string) => markdownBlocks(markdown).map(block => block.html).join('');
  protected threadNumber(thread: ChangeRequestThreadDto): number { return this.selectedThreads().indexOf(thread) + 1; }
  /** Splits proposed text so each unresolved thread's quote is highlighted with its number. */
  protected marked(text: string | undefined): { text: string; thread?: ChangeRequestThreadDto }[] {
    let parts: { text: string; thread?: ChangeRequestThreadDto }[] = [{ text: text ?? '' }];
    for (const thread of this.openThreads()) {
      const quote = thread.quote;
      if (!quote) continue;
      parts = parts.flatMap(part => {
        const at = part.thread ? -1 : part.text.indexOf(quote);
        return at < 0 ? [part] : [{ text: part.text.slice(0, at) }, { text: quote, thread }, { text: part.text.slice(at + quote.length) }].filter(item => item.text);
      });
    }
    return parts;
  }
  /** Open threads whose quote falls in this scenario's title or steps. */
  protected scenarioThreads(scenario: { title: string; text: string }): ChangeRequestThreadDto[] {
    const source = `Scenario: ${scenario.title}\n${scenario.text}`;
    return this.openThreads().filter(thread => thread.quote && source.includes(thread.quote));
  }
  protected requestOnScenario(scenario: { title: string }): void {
    if (this.display() === 'requirement') { this.scenarioRequest.emit(`Scenario: ${scenario.title}`); return; }
    this.quote.set(`Scenario: ${scenario.title}`); this.panelTab.set('decision');
  }
  protected submitDiscussion(event: Event, requirement: RequirementReviewDto): void {
    event.preventDefault();
    const body = this.discussionDraft().trim();
    if (!body || this.threadSaving()) return;
    this.startDiscussion.emit({ requirement, body, mentions: mentionRequests(this.discussionDraft(), this.discussionMentions()) });
    this.discussionDraft.set(''); this.discussionMentions.set([]); this.expandedRef.set(null);
  }
  protected focusThread(thread: ChangeRequestThreadDto): void {
    if (this.display() === 'requirement') { this.markerSelected.emit(thread.ref); return; }
    this.expandedRef.set(thread.ref); this.panelTab.set('discussion');
  }
  protected unresolved(item: DeltaRequirement): number {
    return (this.threads() ?? []).filter(thread => thread.path === this.spec()?.path && thread.requirement === item.heading && thread.status !== 'RESOLVED').length;
  }
  protected capabilityOf(path: string): string { return deltaSpec.exec(path)?.[1] ?? path; }
  protected lastActivity(thread: ChangeRequestThreadDto): Date { return thread.messages.at(-1)?.createdAt ?? thread.requestedAt; }
  /** The viewer requested it and the other side has answered: addressed, or the text changed since. */
  private waitsOn(thread: ChangeRequestThreadDto): boolean {
    return thread.requestedBy.subject === this.viewerSubject() && thread.status !== 'RESOLVED' && (thread.status === 'ADDRESSED' || thread.outdated);
  }
  protected openRequests(filter: 'OPEN' | 'ADDRESSED' | 'RESOLVED'): void {
    this.showRequests.set(!(this.showRequests() && this.requestFilter() === filter)); this.requestFilter.set(filter);
  }
  protected openThread(thread: ChangeRequestThreadDto): void {
    if (this.display() === 'list' || this.display() === 'overview') { this.showRequests.set(false); this.requirementOpened.emit({ path: thread.path, heading: thread.requirement, thread: thread.ref }); return; }
    const file = this.specs().find(item => item.path === thread.path);
    if (file && file !== this.spec()) this.selectSpec(file);
    this.selectedHeading.set(thread.requirement); this.quote.set(''); this.showRequests.set(false); this.focusThread(thread);
  }
  /** Only text from the proposed side can be quoted: the server checks the quote against the decided revision (SP-C-0002). */
  protected captureQuote(): void {
    const selection = window.getSelection();
    const text = selection?.toString().trim() ?? '';
    const inProposed = (node: Node | null | undefined) => !!(node instanceof Element ? node : node?.parentElement)?.closest('[data-quote-source]');
    if (!text || !inProposed(selection?.anchorNode) || !inProposed(selection?.focusNode)) return;
    if (this.display() === 'requirement') this.quoted.emit(text.slice(0, 2000)); else this.quote.set(text.slice(0, 2000));
  }
  protected selectRequirement(item: DeltaRequirement): void {
    if (this.display() === 'list') { this.requirementOpened.emit({ path: this.spec()!.path, heading: item.heading }); return; }
    this.selectedHeading.set(item.heading); this.resetPanel();
  }
  protected selectSpec(file: OpenSpecSnapshotFileDto): void { this.selectedHeading.set(null); this.resetPanel(); this.specSelected.emit(file); }
  private resetPanel(): void { this.quote.set(''); this.panelTab.set(null); this.expandedRef.set(null); }

  constructor() {
    // Move focus into the drawer when it opens so keyboard users land in the dialog.
    effect(() => { if (this.showRequests()) queueMicrotask(() => this.drawerClose()?.nativeElement.focus()); });
    effect(() => { const heading = this.initialHeading(); if (heading) this.selectedHeading.set(heading); });
  }
  protected stepSpec(offset: number): void {
    const specs = this.specs();
    this.selectSpec(specs[(this.specIndex() + offset + specs.length) % specs.length]);
  }
}
