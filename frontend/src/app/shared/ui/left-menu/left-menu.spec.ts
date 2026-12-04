import { TestBed } from '@angular/core/testing';
import { LeftMenu, type MenuGroup, type MenuItem } from './left-menu';

describe('LeftMenu', () => {
  it('keeps sign out accessible and emits it when expanded or collapsed', async () => {
    const fixture = TestBed.createComponent(LeftMenu);
    fixture.componentRef.setInput('groups', []);
    fixture.componentRef.setInput('showSignOut', true);
    let calls = 0;
    fixture.componentInstance.signOut.subscribe(() => calls++);
    await fixture.whenStable();
    const menu = fixture.nativeElement as HTMLElement;
    (menu.querySelector('button[aria-label="Sign out"]') as HTMLButtonElement).click();
    (menu.querySelector('.brand') as HTMLButtonElement).click();
    await fixture.whenStable();
    const signOut = menu.querySelector('button[aria-label="Sign out"]') as HTMLButtonElement;
    expect(signOut.querySelector('.item-label')).toBeNull();
    signOut.click();
    expect(calls).toBe(2);
  });
  it('renders configured groups and counts, emits selection, and keeps collapsed items accessible', async () => {
    const fixture = TestBed.createComponent(LeftMenu);
    const groups: MenuGroup[] = [
      { label: 'Project', items: [{ id: 'overview', label: 'Overview', icon: 'home' }, { id: 'archive', label: 'Archive', icon: 'archive', count: 0 }] },
      { label: 'Workspace', items: [{ id: 'reviews', label: 'My reviews', icon: 'reviews' }] },
    ];
    fixture.componentRef.setInput('groups', groups);
    fixture.componentRef.setInput('activeId', 'archive');
    fixture.componentRef.setInput('context', 'Acme project');
    fixture.componentRef.setInput('baseline', '35de2d2');
    const selected: MenuItem[] = [];
    fixture.componentInstance.itemSelected.subscribe(item => selected.push(item));
    await fixture.whenStable();

    const menu = fixture.nativeElement as HTMLElement;
    expect([...menu.querySelectorAll('nav')].map(nav => nav.getAttribute('aria-label'))).toEqual(['Project', 'Workspace']);
    expect(menu.querySelector('.active ds-badge')?.textContent).toBe('0');
    expect(menu.querySelector('.active')?.getAttribute('aria-current')).toBe('page');
    expect(menu.textContent).toContain('35de2d2');

    (menu.querySelector('.active') as HTMLButtonElement).click();
    expect(selected).toEqual([groups[0].items[1]]);

    (menu.querySelector('.brand') as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(menu.querySelector('.brand')?.getAttribute('aria-expanded')).toBe('false');
    expect(menu.querySelector('button[aria-label="Archive"]')).not.toBeNull();
    expect(menu.textContent).not.toContain('35de2d2');
    (menu.querySelector('.brand') as HTMLButtonElement).click();
    await fixture.whenStable();
    expect(menu.querySelector('.brand')?.getAttribute('aria-expanded')).toBe('true');
  });
});
