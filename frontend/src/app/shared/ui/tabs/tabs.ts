import { Component, input, model } from '@angular/core';
import { Icon, type IconName } from '../icon/icon';

export interface Tab {
  id: string;
  label: string;
  /** Decorative icon before the label. */
  icon?: IconName;
  /** Count shown as a badge after the label. */
  count?: number;
}

const NEXT_KEYS: Record<string, (index: number, count: number) => number> = {
  ArrowRight: (index, count) => (index + 1) % count,
  ArrowLeft: (index, count) => (index - 1 + count) % count,
  Home: () => 0,
  End: (_, count) => count - 1,
};

@Component({
  selector: 'ds-tabs',
  standalone: true,
  imports: [Icon],
  template: `
    <div class="tablist" role="tablist" [attr.aria-label]="label()">
      @for (tab of tabs(); track tab.id; let i = $index) {
        <button type="button" role="tab" [id]="'tab-' + tab.id" [attr.aria-controls]="'panel-' + tab.id"
          [attr.aria-selected]="tab.id === selected()" [attr.tabindex]="tab.id === selected() ? 0 : -1"
          [class.tab--icon]="tab.icon" (click)="selected.set(tab.id)" (keydown)="move($event, i)">
          @if (tab.icon) { <ds-icon [name]="tab.icon" /> }
          <span>{{ tab.label }}{{ tab.count != null ? " " : "" }}</span>@if (tab.count != null) { <span class="count">{{ tab.count }}</span> }
        </button>
      }
    </div>`,
  styleUrl: './tabs.css',
  host: { '[class.ds-tabs--stretch]': 'stretch()' },
})
export class Tabs {
  readonly tabs = input.required<readonly Tab[]>();
  readonly label = input.required<string>();
  readonly selected = model.required<string>();
  readonly stretch = input(false);

  protected move(event: KeyboardEvent, index: number): void {
    const next = NEXT_KEYS[event.key]?.(index, this.tabs().length);
    if (next === undefined) return;
    event.preventDefault();
    this.selected.set(this.tabs()[next].id);
    ((event.target as HTMLElement).parentElement!.children[next] as HTMLElement).focus();
  }
}
