import { Component, input, output, signal } from '@angular/core';
import { Badge } from '../badge/badge';

export type MenuIcon = 'home' | 'specs' | 'changes' | 'archive' | 'reviews' | 'analytics' | 'settings';

export interface MenuItem {
  id: string;
  label: string;
  icon?: MenuIcon;
  count?: number;
}

export interface MenuGroup {
  label: string;
  items: readonly MenuItem[];
}

@Component({
  selector: 'ds-left-menu',
  standalone: true,
  imports: [Badge],
  templateUrl: './left-menu.html',
  styleUrl: './left-menu.css',
})
export class LeftMenu {
  readonly title = input('SpecMorrow');
  readonly context = input('OpenSpec workspace');
  readonly groups = input.required<readonly MenuGroup[]>();
  readonly activeId = input<string>();
  readonly baseline = input<string>();
  readonly build = input<string>();
  readonly showSignOut = input(false);
  readonly signOut = output<void>();
  readonly itemSelected = output<MenuItem>();
  protected readonly collapsed = signal(false);
}
