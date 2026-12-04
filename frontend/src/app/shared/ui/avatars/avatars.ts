import { Component, computed, input } from '@angular/core';

const TONES = 6;

/** Initials from the first two words of a display name, e.g. "Jane Doe" → "JD", "sam" → "S". */
export function initials(name: string): string {
  return name.trim().split(/\s+/).slice(0, 2).map(word => word[0] ?? '').join('').toUpperCase() || '?';
}

/** Stable tint index for a name, so a person keeps the same colour everywhere. */
export function tone(name: string): number {
  let hash = 0;
  for (const char of name.trim().toLowerCase()) hash = (hash * 31 + char.charCodeAt(0)) >>> 0;
  return hash % TONES + 1;
}

@Component({
  selector: 'ds-avatars',
  standalone: true,
  template: `
    @for (name of shown(); track $index) { <span class="ds-avatar" [attr.data-tone]="tone(name)" [title]="name">{{ initials(name) }}</span> }
    @if (hidden().length) { <span class="ds-avatar ds-avatar--more" [title]="hidden().join(', ')">+{{ hidden().length }}</span> }
  `,
  styleUrl: './avatars.css',
  host: {
    '[attr.role]': 'decorative() ? null : "img"',
    '[attr.aria-label]': 'decorative() ? null : names().join(", ")',
    '[attr.aria-hidden]': 'decorative() || null',
    '[class.ds-avatars--sm]': 'size() === "sm"',
  },
})
export class Avatars {
  readonly names = input.required<readonly string[]>();
  /** Avatars shown before the rest collapse into "+N". */
  readonly max = input(3);
  readonly size = input<'sm' | 'md'>('md');
  /** Set when the name is already visible next to the avatar. */
  readonly decorative = input(false);

  protected readonly shown = computed(() => this.names().length > this.max() ? this.names().slice(0, this.max()) : this.names());
  protected readonly hidden = computed(() => this.names().slice(this.shown().length));
  protected readonly initials = initials;
  protected readonly tone = tone;
}
