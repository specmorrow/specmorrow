import { Component, input, inject, model, signal } from '@angular/core';
import type { MentionRecipientDto } from '@core/api/generated';
import { Avatars } from '@shared/ui/avatars/avatars';
import { DsInput } from '@shared/ui/text-field/text-field';
import { MentionDirectory } from './mention-directory';

let nextId = 0;

/** Picks one project member by username or name; empty means the signed-in member (SP-C-0017). */
@Component({
  selector: 'app-member-picker',
  standalone: true,
  imports: [Avatars, DsInput],
  template: `
    <div class="member-picker">
      @if (person(); as chosen) {
        <p class="member-picker-chosen"><span><ds-avatars size="sm" [decorative]="true" [names]="[chosen.displayName]" />{{ chosen.displayName }}@if (chosen.username) { <small>&#64;{{ chosen.username }}</small> }</span>
          <button type="button" [attr.aria-label]="'Remove ' + chosen.displayName + ', use ' + emptyLabel()" (click)="clear()">×</button></p>
      } @else {
        <input dsInput type="search" [id]="fieldId()" autocomplete="off" [placeholder]="emptyLabel() + ' — type a name or username to choose someone else'" [value]="query()"
          role="combobox" aria-autocomplete="list" [attr.aria-expanded]="open()" [attr.aria-controls]="listId"
          [attr.aria-activedescendant]="open() && people().length ? listId + '-' + active() : null"
          (input)="search($any($event.target).value)" (keydown)="key($event)" (blur)="open.set(false)" />
        @if (open()) {
          <div class="member-picker-list">
            @if (state() === 'error') { <p role="alert">People could not be loaded. <button type="button" class="member-picker-retry" (mousedown)="$event.preventDefault()" (click)="search(query())">Retry</button></p> }
            @else if (state() === 'ready' && !people().length) { <p>No project member matches.</p> }
            <ul role="listbox" [id]="listId" aria-label="Project members">
              @for (item of people(); track item.subject) {
                <li role="option" [id]="listId + '-' + $index" [attr.aria-selected]="$index === active()" (mousedown)="$event.preventDefault(); choose(item)">
                  <ds-avatars size="sm" [decorative]="true" [names]="[item.displayName]" /><strong>{{ item.displayName }}</strong>&nbsp;<span>&#64;{{ item.username }}</span>
                </li>
              }
            </ul>
          </div>
        }
      }
    </div>`,
  styles: `
    .member-picker { position: relative; display: grid; }
    .member-picker-chosen { display: flex; align-items: center; justify-content: space-between; gap: var(--ds-space-2); margin: 0; padding: var(--ds-space-2) var(--ds-space-3); border: 1px solid var(--ds-color-border); border-radius: var(--ds-radius-md, 8px); overflow-wrap: anywhere; }
    .member-picker-chosen > span { display: inline-flex; align-items: center; flex-wrap: wrap; gap: var(--ds-space-2); }
    .member-picker-chosen small { color: var(--ds-color-muted); }
    .member-picker-chosen button { min-width: 32px; min-height: 32px; border: 0; background: none; font: inherit; font-size: 18px; cursor: pointer; }
    .member-picker-list { position: absolute; z-index: 5; top: 100%; left: 0; width: min(100%, 360px); margin-top: 4px; border: 1px solid var(--ds-color-border); border-radius: var(--ds-radius-md, 8px); background: var(--ds-color-surface); box-shadow: 0 8px 24px rgb(0 0 0 / 0.12); }
    .member-picker-list p { margin: 0; padding: var(--ds-space-2) var(--ds-space-3); color: var(--ds-color-muted); font-size: var(--ds-font-size-sm); }
    .member-picker-list ul { max-height: 240px; overflow-y: auto; margin: 0; padding: 4px; list-style: none; }
    .member-picker-list li { display: flex; flex-wrap: wrap; align-items: center; gap: var(--ds-space-2); padding: var(--ds-space-2) var(--ds-space-3); border-radius: 6px; cursor: pointer; overflow-wrap: anywhere; }
    .member-picker-list li[aria-selected='true'], .member-picker-list li:hover { background: var(--ds-color-brand-soft); }
    .member-picker-list li span { color: var(--ds-color-muted); }
    .member-picker-retry { border: 0; padding: 0; background: none; color: var(--ds-color-brand); font: inherit; text-decoration: underline; cursor: pointer; }
  `,
})
export class MemberPicker {
  readonly person = model<MentionRecipientDto | null>(null);
  readonly fieldId = input(`member-picker-${nextId}`);
  readonly emptyLabel = input('You');

  protected readonly listId = `member-picker-list-${nextId++}`;
  protected readonly query = signal('');
  protected readonly open = signal(false);
  protected readonly state = signal<'loading' | 'ready' | 'error'>('ready');
  protected readonly people = signal<MentionRecipientDto[]>([]);
  protected readonly active = signal(0);
  private readonly directory = inject(MentionDirectory, { optional: true });
  private request = 0;

  /** A later search makes an earlier answer obsolete. */
  protected async search(value: string): Promise<void> {
    this.query.set(value);
    const prefix = value.trim().replace(/^@/, '');
    const request = ++this.request;
    if (!prefix || !this.directory?.projectRef()) { this.open.set(false); return; }
    this.open.set(true); this.state.set('loading');
    try {
      const found = await this.directory.search(prefix);
      if (request !== this.request) return;
      this.people.set([...found.recipients]); this.active.set(0); this.state.set('ready');
    } catch {
      if (request !== this.request) return;
      this.people.set([]); this.state.set('error');
    }
  }

  protected key(event: KeyboardEvent): void {
    const count = this.people().length;
    if (!this.open()) return;
    if (event.key === 'Escape') { event.preventDefault(); this.open.set(false); }
    else if (event.key === 'ArrowDown' && count) { event.preventDefault(); this.active.set((this.active() + 1) % count); }
    else if (event.key === 'ArrowUp' && count) { event.preventDefault(); this.active.set((this.active() - 1 + count) % count); }
    else if (event.key === 'Enter' && count) { event.preventDefault(); this.choose(this.people()[this.active()]); }
  }

  protected choose(item: MentionRecipientDto): void {
    this.request++;
    this.person.set(item); this.query.set(''); this.open.set(false);
  }

  protected clear(): void {
    this.person.set(null);
  }
}
