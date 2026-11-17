import { TestBed, type ComponentFixture } from '@angular/core/testing';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ProjectApi } from '@core/api/generated';
import { AuthenticationService } from '@core/auth/authentication';
import { ProjectRemoval } from './project-removal';

describe('ProjectRemoval (SP-P-0022)', () => {
  let fixture: ComponentFixture<ProjectRemoval>;
  let remove: ReturnType<typeof vi.spyOn>;
  let removed: string[];
  const host = () => fixture.nativeElement as HTMLElement;
  const settle = async () => { await fixture.whenStable(); fixture.detectChanges(); };
  const dialog = () => host().querySelector('dialog')!;
  const button = (label: string, root: ParentNode = host()) =>
    [...root.querySelectorAll('button')].find(item => item.textContent?.trim() === label) as HTMLButtonElement | undefined;
  const openConfirmation = async () => { button('Remove project')!.click(); await settle(); };

  beforeEach(async () => {
    remove = vi.spyOn(ProjectApi.prototype, 'deleteProject').mockResolvedValue();
    TestBed.configureTestingModule({ providers: [{ provide: AuthenticationService, useValue: { user: () => ({ access_token: 'token' }) } }] });
    fixture = TestBed.createComponent(ProjectRemoval);
    fixture.componentRef.setInput('project', { internalRef: 'project-a', name: 'Payments', canManage: true, member: true });
    removed = [];
    fixture.componentInstance.removed.subscribe(ref => removed.push(ref));
    await settle();
  });
  afterEach(() => { TestBed.resetTestingModule(); vi.restoreAllMocks(); });

  it('Administrator opens the confirmation: names the project, lists what is removed and sends nothing', async () => {
    expect(button('Remove project')!.getAttribute('aria-haspopup')).toBe('dialog');
    expect(dialog().open).toBe(false);
    await openConfirmation();
    expect(dialog().hasAttribute('open')).toBe(true);
    expect(dialog().querySelector('h2')?.textContent).toBe('Remove Payments?');
    const body = dialog().textContent ?? '';
    for (const part of ['specifications', 'changes', 'decisions', 'threads', 'members', 'cannot be undone']) expect(body).toContain(part);
    expect(remove).not.toHaveBeenCalled();
  });

  it('Administrator cancels: Cancel and the close button close the dialog without removing anything', async () => {
    await openConfirmation();
    button('Cancel', dialog())!.click(); await settle();
    expect(dialog().hasAttribute('open')).toBe(false);
    await openConfirmation();
    dialog().querySelector<HTMLButtonElement>('.ds-dialog__close')!.click(); await settle();
    expect(dialog().hasAttribute('open')).toBe(false);
    dialog().dispatchEvent(new Event('close')); await settle();
    expect(remove).not.toHaveBeenCalled();
    expect(removed).toEqual([]);
  });

  it('Administrator confirms removal: calls the API with an idempotency key, closes and reports the removed project', async () => {
    await openConfirmation();
    button('Remove project', dialog())!.click(); await settle();
    expect(remove).toHaveBeenCalledWith({ ref: 'project-a', idempotencyKey: expect.any(String) });
    expect(dialog().hasAttribute('open')).toBe(false);
    expect(removed).toEqual(['project-a']);
  });

  it('disables the confirm button while the request runs', async () => {
    let finish!: () => void;
    remove.mockReturnValue(new Promise<void>(resolve => { finish = resolve; }));
    await openConfirmation();
    button('Remove project', dialog())!.click(); fixture.detectChanges();
    expect(button('Removing…', dialog())!.disabled).toBe(true);
    finish(); await settle();
  });

  it('Removal fails: keeps the dialog open with an accessible error and lets the administrator retry', async () => {
    remove.mockRejectedValueOnce(new Error('boom'));
    await openConfirmation();
    button('Remove project', dialog())!.click(); await settle();
    expect(dialog().hasAttribute('open')).toBe(true);
    expect(dialog().querySelector('[role="alert"]')?.textContent).toContain('could not be removed');
    expect(removed).toEqual([]);
    button('Remove project', dialog())!.click(); await settle();
    expect(remove).toHaveBeenCalledTimes(2);
    expect(removed).toEqual(['project-a']);
  });
});
