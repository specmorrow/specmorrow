import { TestBed, type ComponentFixture } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AccountApi, ProjectApi, type AccountDto, type ProjectMemberDto } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { ProjectMembers } from './project-members';

const account = (accountId: string, firstName: string, lastName: string, enabled = true): AccountDto =>
  ({ accountId, username: firstName.toLowerCase(), email: `${firstName.toLowerCase()}@example.test`, firstName, lastName, enabled, roles: ['USER'] });
const member = (subject: string, owner = false): ProjectMemberDto => ({ subject, assignedAt: new Date('2026-10-16'), owner });

describe('ProjectMembers (SP-P-0020)', () => {
  let fixture: ComponentFixture<ProjectMembers>;
  let list: ReturnType<typeof vi.spyOn>;
  const accounts = [account('sub-owner', 'Jane', 'Doe'), account('sub-ada', 'Ada', 'Lovelace'), account('sub-alan', 'Alan', 'Turing'), account('sub-off', 'Alana', 'Off', false)];
  const text = () => fixture.nativeElement.textContent as string;
  const settle = async () => { await fixture.whenStable(); fixture.detectChanges(); };
  const button = (label: string) => fixture.nativeElement.querySelector(`button[aria-label="${label}"]`) as HTMLButtonElement | null;
  const search = async (value: string) => {
    const input = fixture.nativeElement.querySelector('#member-search') as HTMLInputElement;
    input.value = value; input.dispatchEvent(new Event('input')); await settle();
  };
  const render = async () => {
    TestBed.configureTestingModule({ providers: [{ provide: AuthenticationService, useValue: { user: () => ({ access_token: 'token' }) } }] });
    fixture = TestBed.createComponent(ProjectMembers); fixture.componentRef.setInput('projectRef', 'project-a'); await settle();
  };

  beforeEach(() => {
    list = vi.spyOn(ProjectApi.prototype, 'listProjectMembers').mockResolvedValue([member('sub-owner', true), member('sub-ada'), member('sub-gone')]);
    vi.spyOn(AccountApi.prototype, 'listAccounts').mockResolvedValue(accounts);
  });
  afterEach(() => { TestBed.resetTestingModule(); vi.restoreAllMocks(); });

  it('Administrator views members: lists names with avatars, marks the owner, and offers no owner removal', async () => {
    await render();
    const rows = [...fixture.nativeElement.querySelectorAll('.member-list li')].map(row => (row as HTMLElement).textContent);
    expect(rows).toHaveLength(3);
    expect(rows[0]).toContain('Jane Doe'); expect(rows[0]).toContain('Owner');
    expect(rows[2]).toContain('sub-gone'); expect(rows[2]).toContain('No workspace account');
    expect(fixture.nativeElement.querySelectorAll('.member-list ds-avatars')).toHaveLength(3);
    expect(button('Remove Jane Doe')).toBeNull(); expect(button('Remove Ada Lovelace')).toBeTruthy();
  });

  it('Administrator adds a member: searches enabled non-members and adds through the membership API', async () => {
    const add = vi.spyOn(ProjectApi.prototype, 'addProjectMember').mockResolvedValue(member('sub-alan'));
    await render();
    await search('al');
    expect(button('Add Alan Turing')).toBeTruthy(); expect(button('Add Alana Off')).toBeNull(); expect(button('Add Ada Lovelace')).toBeNull();
    button('Add Alan Turing')!.click(); await settle();
    expect(add).toHaveBeenCalledWith({ ref: 'project-a', addProjectMemberRequest: { subject: 'sub-alan' } });
    expect(fixture.nativeElement.querySelectorAll('.member-list li')).toHaveLength(4);
    expect((fixture.nativeElement.querySelector('#member-search') as HTMLInputElement).value).toBe('');
  });

  it('Administrator removes a member: removes through the membership API', async () => {
    const remove = vi.spyOn(ProjectApi.prototype, 'removeProjectMember').mockResolvedValue();
    await render();
    button('Remove Ada Lovelace')!.click(); await settle();
    expect(remove).toHaveBeenCalledWith({ ref: 'project-a', removeProjectMemberRequest: { subject: 'sub-ada' } });
    expect(text()).not.toContain('Ada Lovelace');
  });

  it('Membership request fails: keeps the list and shows an accessible error with retry', async () => {
    vi.spyOn(ProjectApi.prototype, 'removeProjectMember').mockRejectedValue(new Error('down'));
    await render();
    button('Remove Ada Lovelace')!.click(); await settle();
    expect(fixture.nativeElement.querySelector('ds-alert[role="alert"]').textContent).toContain('Ada Lovelace could not be removed. Try again.');
    expect(text()).toContain('Ada Lovelace');

    list.mockRejectedValueOnce(new Error('down')); TestBed.resetTestingModule(); await render();
    expect(text()).toContain('Members could not be loaded.');
    list.mockResolvedValue([member('sub-owner', true)]);
    (fixture.nativeElement.querySelector('button') as HTMLButtonElement).click(); await settle();
    expect(fixture.nativeElement.querySelectorAll('.member-list li')).toHaveLength(1);
  });
});
