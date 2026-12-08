import { Component, ElementRef, inject, input, model, signal, viewChild } from '@angular/core';
import type { MentionRecipientDto } from '@core/api/generated';
import { Avatars } from '@shared/ui/avatars/avatars';
import { DsInput } from '@shared/ui/text-field/text-field';
import { MentionDirectory } from './mention-directory';
import { adjustMentions, typedMention, type DraftMention } from './mention-text';

let nextId = 0;

/** A message textarea that suggests project members after @ and keeps the chosen ones as mentions (SP-C-0015). */
@Component({
  selector: 'app-mention-field',
  standalone: true,
  imports: [Avatars, DsInput],
  template: `
    <div class="mention-field">
      <textarea dsInput #area [id]="fieldId()" [attr.rows]="rows()" [maxLength]="maxLength()" [placeholder]="placeholder()" [value]="value()" [disabled]="disabled()"
        [required]="required()" [attr.aria-required]="required() || null" role="combobox" aria-autocomplete="list" [attr.aria-expanded]="open()" [attr.aria-controls]="listId"
        [attr.aria-activedescendant]="open() && people().length ? listId + '-' + active() : null" [attr.aria-describedby]="hintId"
        (input)="edit()" (keydown)="key($event)" (click)="lookUp()" (blur)="close()"></textarea>
      @if (open()) {
        <div class="mention-suggestions">
          @if (state() === 'error') { <p role="alert">People could not be loaded. <button type="button" class="mention-retry" (mousedown)="$event.preventDefault()" (click)="lookUp(true)">Retry</button></p> }
          @else if (state() === 'ready' && !people().length) { <p>No project member matches.</p> }
          <ul role="listbox" [id]="listId" aria-label="People to mention">
            @for (person of people(); track person.subject) {
              <li role="option" [id]="listId + '-' + $index" [attr.aria-selected]="$index === active()" (mousedown)="$event.preventDefault(); choose(person)">
                <ds-avatars size="sm" [decorative]="true" [names]="[person.displayName]" /><strong>&#64;{{ person.username }}</strong>&nbsp;<span>{{ person.displayName }}</span>
              </li>
            }
          </ul>
        </div>
      }
      <p class="ds-visually-hidden" [id]="hintId">Type &#64; and a first name or username to mention a project member. Choosing a person adds this message to their My reviews.</p>
      <p class="ds-visually-hidden" aria-live="polite">{{ announcement() }}</p>
    </div>`,
  styles: `
    .mention-field { position: relative; display: grid; }
    .mention-suggestions { position: absolute; z-index: 5; top: 100%; left: 0; width: min(100%, 360px); margin-top: 4px; border: 1px solid var(--ds-color-border); border-radius: var(--ds-radius-md, 8px); background: var(--ds-color-surface); box-shadow: 0 8px 24px rgb(0 0 0 / 0.12); }
    .mention-suggestions p { margin: 0; padding: var(--ds-space-2) var(--ds-space-3); color: var(--ds-color-muted); font-size: var(--ds-font-size-sm); }
    .mention-suggestions ul { max-height: 240px; overflow-y: auto; margin: 0; padding: 4px; list-style: none; }
    .mention-suggestions li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--ds-space-2); padding: var(--ds-space-2) var(--ds-space-3); border-radius: 6px; cursor: pointer; overflow-wrap: anywhere; }
    .mention-suggestions li[aria-selected='true'], .mention-suggestions li:hover { background: var(--ds-color-brand-soft); }
    .mention-suggestions li span { color: var(--ds-color-muted); }
    .mention-retry { border: 0; padding: 0; background: none; color: var(--ds-color-brand); font: inherit; text-decoration: underline; cursor: pointer; }
  `,
})
export class MentionField {
  readonly value = model('');
  readonly mentions = model<DraftMention[]>([]);
  readonly fieldId = input(`mention-field-${nextId}`);
  readonly placeholder = input('');
  readonly rows = input(3);
  readonly maxLength = input(2000);
  readonly disabled = input(false);
  readonly required = input(false);

  protected readonly listId = `mention-list-${nextId}`;
  protected readonly hintId = `mention-hint-${nextId++}`;
  protected readonly open = signal(false);
  protected readonly state = signal<'loading' | 'ready' | 'error'>('ready');
  protected readonly people = signal<MentionRecipientDto[]>([]);
  protected readonly active = signal(0);
  protected readonly announcement = signal('');
  private readonly area = viewChild.required<ElementRef<HTMLTextAreaElement>>('area');
  private readonly directory = inject(MentionDirectory, { optional: true });
  private typed: { start: number; prefix: string } | null = null;
  private request = 0;

  protected edit(): void {
    const next = this.area().nativeElement.value;
    this.mentions.set(adjustMentions(this.value(), next, this.mentions()));
    this.value.set(next);
    void this.lookUp();
  }

  /** Looks up the @prefix at the caret; a later lookup or edit makes an earlier answer obsolete. */
  protected async lookUp(retry = false): Promise<void> {
    const area = this.area().nativeElement;
    const typed = this.directory?.projectRef() ? typedMention(area.value, area.selectionStart ?? area.value.length) : null;
    if (!typed || this.mentions().some(mention => typed.start >= mention.start && typed.start < mention.end)) { this.close(); return; }
    if (!retry && this.open() && typed.prefix === this.typed?.prefix && this.state() !== 'error') { this.typed = typed; return; }
    this.typed = typed;
    const request = ++this.request;
    this.open.set(true); this.state.set('loading');
    try {
      const found = await this.directory!.search(typed.prefix);
      if (request !== this.request) return;
      this.people.set([...found.recipients]); this.active.set(0); this.state.set('ready');
      this.announcement.set(found.recipients.length ? `${found.recipients.length} ${found.recipients.length === 1 ? 'person' : 'people'} found${found.hasMore ? ', type more to narrow' : ''}` : 'No project member matches');
    } catch {
      if (request !== this.request) return;
      this.people.set([]); this.state.set('error'); this.announcement.set('People could not be loaded');
    }
  }

  protected key(event: KeyboardEvent): void {
    if (!this.open()) return;
    const count = this.people().length;
    if (event.key === 'Escape') { event.preventDefault(); this.close(); }
    else if (event.key === 'ArrowDown' && count) { event.preventDefault(); this.active.set((this.active() + 1) % count); }
    else if (event.key === 'ArrowUp' && count) { event.preventDefault(); this.active.set((this.active() - 1 + count) % count); }
    else if ((event.key === 'Enter' || event.key === 'Tab') && count) { event.preventDefault(); this.choose(this.people()[this.active()]); }
  }

  protected choose(person: MentionRecipientDto): void {
    const area = this.area().nativeElement, typed = this.typed;
    if (!typed) return;
    const end = typed.start + 1 + typed.prefix.length, token = `@${person.username}`;
    const next = `${area.value.slice(0, typed.start)}${token} ${area.value.slice(end)}`;
    const moved = adjustMentions(area.value, next, this.mentions());
    this.mentions.set([...moved, { subject: person.subject, username: person.username, start: typed.start, end: typed.start + token.length }].sort((a, b) => a.start - b.start));
    this.value.set(next);
    area.value = next;
    const caret = typed.start + token.length + 1;
    area.setSelectionRange(caret, caret);
    this.announcement.set(`Mentioned ${person.displayName}`);
    this.close();
  }

  protected close(): void {
    this.request++;
    this.typed = null;
    this.open.set(false);
  }
}
