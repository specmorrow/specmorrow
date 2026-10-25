import { Component, input } from '@angular/core';

export type IconName = 'specs' | 'changes' | 'person' | 'mention' | 'people' | 'list' | 'clock' | 'pencil' | 'cross';

/** Decorative icons: documents for specs and changes, people for review activity, status marks for filters; the caller supplies the accessible text. */
@Component({
  selector: 'ds-icon',
  standalone: true,
  template: `<svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round">
    @switch (name()) {
      @case ('specs') { <path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8zM14 3v5h5" /><path d="M9 13h6M9 17h6" /> }
      @case ('changes') { <path d="M14 3H7a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V8zM14 3v5h5" /><path d="M8 13h4M10 11v4M12 17h4" /> }
      @case ('person') { <circle cx="12" cy="8" r="4" /><path d="M4 21a8 8 0 0 1 16 0" /> }
      @case ('mention') { <circle cx="12" cy="12" r="4" /><path d="M16 8v5a3 3 0 0 0 6 0v-1a10 10 0 1 0-4 8" /> }
      @case ('list') { <path d="M9 6h11M9 12h11M9 18h11" /><path d="M4.5 6h.01M4.5 12h.01M4.5 18h.01" stroke-width="2.4" /> }
      @case ('clock') { <circle cx="12" cy="12" r="9" /><path d="M12 7v5l3 2" /> }
      @case ('pencil') { <path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L8 18l-4 1 1-4z" /><path d="M14.5 5.5l3 3" /> }
      @case ('cross') { <circle cx="12" cy="12" r="9" /><path d="M9 9l6 6M15 9l-6 6" /> }
      @case ('people') { <circle cx="9" cy="8" r="3.5" /><path d="M2.5 20a6.5 6.5 0 0 1 13 0M16 4.5a3.5 3.5 0 0 1 0 7M18 13.5a6.5 6.5 0 0 1 3.5 6.5" /> }
    }
  </svg>`,
  styles: ':host { display: inline-flex; flex: none; width: 1.25em; height: 1.25em; } svg { width: 100%; height: 100%; }',
  host: { 'aria-hidden': 'true' },
})
export class Icon {
  readonly name = input.required<IconName>();
}
