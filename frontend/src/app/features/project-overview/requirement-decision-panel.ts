import { Component, computed, effect, input, output, signal } from '@angular/core';
import { DatePipe } from '@angular/common';
import type { ChangeRequestThreadDto, DecisionEventDto, MentionRecipientDto, MentionRequest, RecordRequirementDecisionRequestDecisionEnum, RequirementReviewDto } from '@core/api/generated';
import { Alert } from '@shared/ui/alert/alert';
import { DsButton } from '@shared/ui/button/button';
import { DsInput } from '@shared/ui/text-field/text-field';
import { Badge } from '@shared/ui/badge/badge';
import { Avatars } from '@shared/ui/avatars/avatars';
import { Loading } from '@shared/ui/spinner/loading';
import { Skeleton } from '@shared/ui/skeleton/skeleton';
import { MemberPicker } from './member-picker';
import { MentionField } from './mention-field';
import { mentionRequests, type DraftMention } from './mention-text';

export type ActivityState = 'idle' | 'loading' | 'ready' | 'error';
/** One Activity line: a decision, or a reply or status change on one of the requirement's threads (SP-RV-0009). */
type ActivityItem =
  | { kind: 'decision'; at: Date; event: DecisionEventDto; thread?: ChangeRequestThreadDto; number?: number }
  | { kind: 'thread'; at: Date; actor: string; action: string; icon: string; thread: ChangeRequestThreadDto; number: number };
export interface DecisionChoice { requirement: RequirementReviewDto; decision: RecordRequirementDecisionRequestDecisionEnum; reason?: string; quote?: string; suggestion?: string; mentions?: MentionRequest[]; requester?: string; }

let nextId = 0;

/** The decision panel: header with current outcome, decision record, decision form (SP-RV-0010) and Activity block (SP-RV-0009). */
@Component({
  selector: 'app-requirement-decision-panel',
  standalone: true,
  imports: [DatePipe, DsButton, DsInput, Badge, Avatars, Alert, MentionField, MemberPicker, Loading, Skeleton],
  templateUrl: './requirement-decision-panel.html',
  styleUrl: './requirement-decision-panel.css',
})
export class RequirementDecisionPanel {
  readonly requirement = input.required<RequirementReviewDto>();
  readonly viewerName = input('');
  /** False for administrators who can read the project but are not members (SP-P-0019). */
  readonly canDecide = input(true);
  readonly saving = input(false);
  readonly events = input<readonly DecisionEventDto[] | null>(null);
  readonly state = input<ActivityState>('idle');
  /** Passage selected in the requirement text; attached to a change request (SP-C-0002). */
  readonly quote = input('');
  /** Whether the host lets the member select a passage to quote. */
  readonly quotable = input(false);
  readonly decision = output<DecisionChoice>();
  readonly clearQuote = output<void>();
  readonly retry = output<void>();
  /** This requirement's threads in Discussion-panel order; their replies and status changes join the activity. */
  readonly threads = input<readonly ChangeRequestThreadDto[]>([]);
  readonly openThread = output<ChangeRequestThreadDto>();
  /** The requirement page shows activity in its History section and opens the form with an outcome chosen (SP-RV-0041). */
  readonly showActivity = input(true);
  readonly preset = input<RecordRequirementDecisionRequestDecisionEnum | null>(null);

  protected readonly id = `decision-${nextId++}`;
  protected readonly maxReason = 2000;
  protected readonly outcomes: readonly { value: RecordRequirementDecisionRequestDecisionEnum; label: string }[] = [
    { value: 'APPROVED', label: 'Approve' }, { value: 'CHANGES_REQUESTED', label: 'Request change' }, { value: 'REJECTED', label: 'Reject' },
  ];
  protected readonly labels: Readonly<Record<string, string>> = { APPROVED: 'Approved', REJECTED: 'Rejected', CHANGES_REQUESTED: 'Changes requested' };
  protected readonly tones: Readonly<Record<string, 'added' | 'modified' | 'removed'>> = { APPROVED: 'added', CHANGES_REQUESTED: 'modified', REJECTED: 'removed' };
  protected readonly icons: Readonly<Record<string, string>> = { APPROVED: '✓', REJECTED: '×', CHANGES_REQUESTED: '↻' };
  protected readonly choice = signal<RecordRequirementDecisionRequestDecisionEnum | null>(null);
  protected readonly reason = signal('');
  protected readonly reasonMentions = signal<DraftMention[]>([]);
  /** Someone else the change is requested on behalf of; null is the signed-in member (SP-C-0017). */
  protected readonly requester = signal<MentionRecipientDto | null>(null);
  protected readonly suggestion = signal('');
  protected readonly requesting = computed(() => this.choice() === 'CHANGES_REQUESTED');
  protected readonly needsReason = computed(() => this.choice() === 'CHANGES_REQUESTED' || this.choice() === 'REJECTED');
  protected readonly canSubmit = computed(() => !this.saving() && this.choice() !== null && (!this.needsReason() || Boolean(this.reason().trim())));
  protected readonly own = computed(() => (this.events() ?? []).filter(event => event.path === this.requirement().path && event.requirement === this.requirement().requirement));
  protected readonly timeline = computed<ActivityItem[]>(() => {
    const threads = this.threads();
    // A thread is created at its decision's instant by the same member, which pairs them without a shared identifier.
    const threadOf = (event: DecisionEventDto) => event.decision === 'CHANGES_REQUESTED'
      ? threads.find(thread => thread.requestedAt.getTime() === event.decidedAt.getTime() && thread.requestedBy.subject === event.decidedBy.subject) : undefined;
    const decisions: ActivityItem[] = this.own().map(event => {
      const thread = threadOf(event);
      return { kind: 'decision', at: event.decidedAt, event, thread, number: thread ? threads.indexOf(thread) + 1 : undefined };
    });
    const actions: Readonly<Record<string, [string, string]>> = { ADDRESSED: ['marked addressed', '✓'], RESOLVED: ['resolved', '✓'], OPEN: ['reopened', '↻'] };
    // A change request's opening message is its decision event; a discussion's is listed as started.
    const replies: ActivityItem[] = threads.flatMap((thread, index) => thread.messages.filter(message => message.kind !== 'REQUEST' || thread.kind === 'DISCUSSION').map(message => {
      const [action, icon] = message.kind === 'REQUEST' ? ['started a discussion', '?'] : message.kind === 'REPLY' ? ['replied', '↩'] : actions[message.status!];
      return { kind: 'thread' as const, at: message.createdAt, actor: message.author.displayName, action, icon, thread, number: index + 1 };
    }));
    return [...decisions, ...replies].sort((a, b) => b.at.getTime() - a.at.getTime());
  });

  constructor() {
    // Preselect only an existing decision; a pending requirement starts with nothing chosen.
    effect(() => this.choice.set(this.preset() ?? this.currentDecision()));
    // Quoting a passage or scenario is how a change request starts, so it preselects Request change.
    effect(() => { if (this.quote()) this.choice.set('CHANGES_REQUESTED'); });
  }

  private currentDecision(): RecordRequirementDecisionRequestDecisionEnum | null {
    const decision = this.requirement().decision;
    return decision === 'PENDING' ? null : decision;
  }

  protected submit(event: Event): void {
    event.preventDefault();
    const decision = this.choice();
    if (!this.canSubmit() || !decision) return;
    const reason = this.reason().trim();
    const choice: DecisionChoice = reason ? { requirement: this.requirement(), decision, reason } : { requirement: this.requirement(), decision };
    const quote = this.quote().trim(), suggestion = this.suggestion().trim();
    if (this.requesting() && quote) choice.quote = quote;
    if (this.requesting() && suggestion) choice.suggestion = suggestion;
    // Only a change request opens a thread message, so only its rationale notifies anyone (SP-C-0014).
    const mentioned = mentionRequests(this.reason(), this.reasonMentions());
    if (this.requesting() && mentioned.length) choice.mentions = mentioned;
    const requester = this.requester();
    if (this.requesting() && requester) choice.requester = requester.subject;
    this.decision.emit(choice);
    this.choice.set(this.preset() ?? this.currentDecision()); this.reason.set(''); this.reasonMentions.set([]); this.requester.set(null); this.suggestion.set('');
    if (quote) this.clearQuote.emit();
  }
}
