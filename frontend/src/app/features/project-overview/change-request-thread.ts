import { afterRenderEffect, Component, computed, ElementRef, inject, input, output, signal } from '@angular/core';
import { DatePipe, NgTemplateOutlet } from '@angular/common';
import type { ChangeRequestThreadDto, MentionRequest, UpdateChangeRequestThreadStatusRequestStatusEnum } from '@core/api/generated';
import { DsButton } from '@shared/ui/button/button';
import { Dialog } from '@shared/ui/dialog/dialog';
import { Badge } from '@shared/ui/badge/badge';
import { Avatars } from '@shared/ui/avatars/avatars';
import { MentionField } from './mention-field';
import { mentionParts, mentionRequests, type DraftMention } from './mention-text';

export interface ThreadReply { thread: ChangeRequestThreadDto; body: string; mentions?: MentionRequest[]; }
export interface ThreadStatusChange { thread: ChangeRequestThreadDto; status: UpdateChangeRequestThreadStatusRequestStatusEnum; }

let nextId = 0;

/** One change-request thread: request, quote, suggested wording, messages and the actions the viewer may take (SP-C-0007). */
@Component({
  selector: 'app-change-request-thread',
  standalone: true,
  imports: [DatePipe, NgTemplateOutlet, DsButton, Dialog, Badge, Avatars, MentionField],
  templateUrl: './change-request-thread.html',
  styleUrl: './change-request-thread.css',
})
export class ChangeRequestThread {
  readonly thread = input.required<ChangeRequestThreadDto>();
  readonly viewerSubject = input('');
  readonly canDiscuss = input(true);
  readonly saving = input(false);
  /** Collapsed threads render as one row; the comparison expands one at a time (SP-C-0007). */
  readonly expanded = input(true);
  /** Matches the numbered marker on the quoted passage, when the passage is shown. */
  readonly number = input<number | null>(null);
  /** A message opened from My reviews, marked and scrolled into view (SP-RV-0016). */
  readonly focusMessage = input<string | null>(null);
  readonly expand = output<void>();
  readonly reply = output<ThreadReply>();
  readonly statusChange = output<ThreadStatusChange>();

  protected readonly id = `thread-${nextId++}`;
  protected readonly maxBody = 2000;
  protected readonly draft = signal('');
  protected readonly draftMentions = signal<DraftMention[]>([]);
  protected readonly parts = mentionParts;
  protected readonly statusLabels: Readonly<Record<string, string>> = { OPEN: 'Open', ADDRESSED: 'Addressed', RESOLVED: 'Resolved' };
  protected readonly statusTones: Readonly<Record<string, 'modified' | 'neutral' | 'added'>> = { OPEN: 'modified', ADDRESSED: 'neutral', RESOLVED: 'added' };
  protected readonly discussion = computed(() => this.thread().kind === 'DISCUSSION');
  // The member who entered a request on someone's behalf may also resolve or reopen it (SP-C-0005, SP-C-0016).
  protected readonly isRequester = computed(() => this.thread().requestedBy.subject === this.viewerSubject() || this.thread().enteredBy?.subject === this.viewerSubject());
  protected readonly replies = computed(() => this.thread().messages.filter(message => message.kind !== 'REQUEST'));
  protected readonly opening = computed(() => this.thread().messages.find(message => message.kind === 'REQUEST'));
  protected readonly reason = computed(() => this.opening()?.body ?? '');
  // Offered to project members only; the client cannot see the external reviewer role, so propose_change refuses one who is a member (SP-C-0020, SP-K-0014).
  protected readonly canPropose = computed(() => this.canDiscuss() && !this.discussion() && this.thread().status === 'OPEN' && !!this.thread().number);
  protected readonly command = computed(() => `/mcp__specmorrow__propose-change ${this.thread().number}`);
  protected readonly plainRequest = computed(() => `Ask your assistant to use the Specmorrow propose-change prompt for ${this.thread().number}.`);
  protected readonly proposing = signal(false);
  protected readonly copyNotice = signal('');

  private readonly element = inject<ElementRef<HTMLElement>>(ElementRef);

  constructor() {
    afterRenderEffect(() => {
      const ref = this.focusMessage();
      if (ref) this.element.nativeElement.querySelector(`[data-message="${CSS.escape(ref)}"]`)?.scrollIntoView({ block: 'center' });
    });
  }

  protected submit(event: Event): void {
    event.preventDefault();
    const body = this.draft().trim();
    if (!body || this.saving()) return;
    this.reply.emit({ thread: this.thread(), body, mentions: mentionRequests(this.draft(), this.draftMentions()) });
    this.draft.set('');
    this.draftMentions.set([]);
  }

  /** Puts {@code text} on the clipboard and says so, or says it could not (SP-C-0019, SP-C-0020). */
  protected async copy(text: string): Promise<void> {
    try {
      await navigator.clipboard.writeText(text);
      this.copyNotice.set(`Copied ${text}`);
    } catch {
      this.copyNotice.set('Could not copy. Select the text and copy it.');
    }
  }

  protected setStatus(status: UpdateChangeRequestThreadStatusRequestStatusEnum): void {
    if (!this.saving()) this.statusChange.emit({ thread: this.thread(), status });
  }
}
