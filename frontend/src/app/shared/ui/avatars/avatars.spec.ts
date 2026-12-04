import { Component } from '@angular/core';
import { TestBed } from '@angular/core/testing';
import { Avatars, initials, tone } from './avatars';

@Component({
  standalone: true,
  imports: [Avatars],
  template: `<ds-avatars [names]="team" /><ds-avatars size="sm" [decorative]="true" [names]="['Sam']" />`,
})
class Host { team = ['Jane Doe', 'Sam', 'Ida de Vries', 'Ann Lee', 'Bo Ek']; }

describe('Avatars', () => {
  it('derives initials and a stable tone from the name', () => {
    expect(['Jane Doe', 'sam', 'Ida de Vries', '  '].map(initials)).toEqual(['JD', 'S', 'ID', '?']);
    expect(tone('Jane Doe')).toBe(tone(' jane doe '));
    expect(tone('Sam')).toBeGreaterThanOrEqual(1); expect(tone('Sam')).toBeLessThanOrEqual(6);
  });

  it('stacks up to max avatars, summarises the rest, and labels the group', async () => {
    const fixture = TestBed.createComponent(Host);
    await fixture.whenStable();
    const [stack, single] = [...(fixture.nativeElement as HTMLElement).querySelectorAll('ds-avatars')];

    expect([...stack.querySelectorAll('.ds-avatar')].map(avatar => avatar.textContent?.trim())).toEqual(['JD', 'S', 'ID', '+2']);
    expect(stack.querySelector('.ds-avatar--more')?.getAttribute('title')).toBe('Ann Lee, Bo Ek');
    expect(stack.getAttribute('role')).toBe('img');
    expect(stack.getAttribute('aria-label')).toBe('Jane Doe, Sam, Ida de Vries, Ann Lee, Bo Ek');
    expect(single.getAttribute('aria-hidden')).toBe('true');
    expect(single.getAttribute('role')).toBeNull();
    expect(single.className).toBe('ds-avatars--sm');
  });
});
