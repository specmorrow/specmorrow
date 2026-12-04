import { Injectable, signal } from '@angular/core';
import { UserManager, WebStorageStateStore, type User } from 'oidc-client-ts';

declare global {
  interface Window {
    __SPECMORROW_CONFIG__?: {
      keycloakAuthority?: string;
      keycloakClientId?: string;
    };
  }
}

export function oidcSettings() {
  const config = window.__SPECMORROW_CONFIG__;
  return {
    authority: config?.keycloakAuthority ?? 'http://localhost:8081/realms/specmorrow',
    client_id: config?.keycloakClientId ?? 'specmorrow-web',
    redirect_uri: window.location.origin,
    post_logout_redirect_uri: window.location.origin,
    response_type: 'code',
    scope: 'openid profile email',
    userStore: new WebStorageStateStore({ store: window.sessionStorage }),
  };
}

export function cleanOidcCallbackUrl(): void {
  const url = new URL(window.location.href);
  for (const parameter of ['code', 'state', 'session_state', 'iss', 'error', 'error_description', 'error_uri']) {
    url.searchParams.delete(parameter);
  }
  window.history.replaceState(window.history.state, '', url.pathname + url.search + url.hash);
}

@Injectable({ providedIn: 'root' })
export class AuthenticationService {
  private readonly manager = new UserManager(oidcSettings());
  readonly user = signal<User | null>(null);
  readonly isLoading = signal(true);
  readonly error = signal('');

  async initialize(): Promise<void> {
    const params = new URLSearchParams(window.location.search);
    const isSigninCallback = params.has('code') || params.has('error');
    const isSignoutCallback = params.has('state') && !isSigninCallback;
    const isCallback = isSigninCallback || isSignoutCallback;
    try {
      if (isSigninCallback) {
        const user = await this.manager.signinCallback() ?? null;
        this.setActiveUser(user);
        const returnPath = (user?.state as { returnPath?: unknown } | undefined)?.returnPath;
        if (typeof returnPath === 'string' && returnPath.startsWith('/') && !returnPath.startsWith('//') && !returnPath.includes('\\')) {
          window.history.replaceState(window.history.state, '', returnPath);
        }
      }
      else if (isSignoutCallback) await this.manager.signoutCallback();
      else this.setActiveUser(await this.manager.getUser() ?? null);
    } catch {
      this.error.set(isSignoutCallback ? 'Sign out could not be completed. Please try again.' : 'Sign in could not be completed. Please try again.');
    } finally {
      if (isCallback) cleanOidcCallbackUrl();
      this.isLoading.set(false);
    }
  }

  async signIn(): Promise<void> {
    this.error.set('');
    try {
      await this.manager.signinRedirect({ state: { returnPath: window.location.pathname + window.location.search + window.location.hash } });
    } catch {
      this.error.set('Sign in could not be started. Please try again.');
    }
  }

  async signOut(): Promise<void> {
    this.error.set('');
    try {
      await this.manager.signoutRedirect();
    } catch {
      this.error.set('Sign out could not be completed. Please try again.');
    }
  }

  private setActiveUser(user: User | null): void {
    this.user.set(user && !user.expired ? user : null);
  }
}
