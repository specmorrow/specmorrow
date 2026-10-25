import { TestBed } from '@angular/core/testing';
import { signal } from '@angular/core';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { AuthenticationService } from '@core/auth/authentication';
import { LandingPage } from './landing-page';

describe('landing page authentication actions', () => {
  afterEach(() => vi.restoreAllMocks());

  it('starts sign-in for a signed-out visitor', async () => {
    const signIn = vi.fn();
    const auth = {
      isLoading: signal(false),
      user: signal(null),
      error: signal(''),
      signIn,
      signOut: vi.fn(),
    } as unknown as AuthenticationService;
    TestBed.configureTestingModule({ imports: [LandingPage] }).overrideProvider(AuthenticationService, { useValue: auth });
    const fixture = TestBed.createComponent(LandingPage);
    await fixture.whenStable();

    const button = fixture.nativeElement.querySelector('.sign-in') as HTMLButtonElement;
    expect(button.textContent).toContain('Sign in to SpecMorrow');
    button.click();
    expect(signIn).toHaveBeenCalledOnce();
  });

  it('shows the signed-in identity and allows sign-out', async () => {
    const signOut = vi.fn();
    const auth = {
      isLoading: signal(false),
      user: signal({ profile: { name: 'Ari Reviewer' } }),
      error: signal(''),
      signIn: vi.fn(),
      signOut,
    } as unknown as AuthenticationService;
    TestBed.configureTestingModule({ imports: [LandingPage] }).overrideProvider(AuthenticationService, { useValue: auth });
    const fixture = TestBed.createComponent(LandingPage);
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('[role="status"]')?.textContent).toContain('Ari Reviewer');
    fixture.nativeElement.querySelector('.sign-in').click();
    expect(signOut).toHaveBeenCalledOnce();
  });

  it('announces authentication errors accessibly', async () => {
    const auth = {
      isLoading: signal(false),
      user: signal(null),
      error: signal('Sign in could not be completed. Please try again.'),
      signIn: vi.fn(),
      signOut: vi.fn(),
    } as unknown as AuthenticationService;
    TestBed.configureTestingModule({ imports: [LandingPage] }).overrideProvider(AuthenticationService, { useValue: auth });
    const fixture = TestBed.createComponent(LandingPage);
    await fixture.whenStable();

    expect(fixture.nativeElement.querySelector('[role="alert"]')?.textContent).toContain('Sign in could not be completed');
  });
});
