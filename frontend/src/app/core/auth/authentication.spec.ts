import { afterEach, describe, expect, it, vi } from 'vitest';
import { User, UserManager } from 'oidc-client-ts';
import { AuthenticationService, cleanOidcCallbackUrl, oidcSettings } from './authentication';

afterEach(() => {
  delete window.__SPECMORROW_CONFIG__;
  window.history.replaceState(null, '', '/');
  vi.restoreAllMocks();
});

describe('OIDC authentication', () => {
  it('uses runtime settings and the current origin for redirects', () => {
    window.__SPECMORROW_CONFIG__ = {
      keycloakAuthority: 'https://identity.example.test/realms/team',
      keycloakClientId: 'specmorrow-test',
    };

    const settings = oidcSettings();

    expect(settings.authority).toBe('https://identity.example.test/realms/team');
    expect(settings.client_id).toBe('specmorrow-test');
    expect(settings.redirect_uri).toBe(window.location.origin);
    expect(settings.post_logout_redirect_uri).toBe(window.location.origin);
    expect(settings.response_type).toBe('code');
    expect(settings.scope).toBe('openid profile email');
  });

  it('processes the login callback once and preserves the rest of the URL', async () => {
    const user = new User({
      access_token: 'access-token',
      token_type: 'Bearer',
      expires_at: Math.floor(Date.now() / 1000) + 3600,
      profile: { sub: 'reviewer', iss: oidcSettings().authority, aud: oidcSettings().client_id, exp: 9999999999, iat: 1 },
    });
    window.history.replaceState({ app: 'state' }, '', '/?code=single-use&state=login-state&session_state=session&iss=issuer&view=changes#review');
    const callback = vi.spyOn(UserManager.prototype, 'signinCallback').mockResolvedValue(user);
    const auth = new AuthenticationService();

    await auth.initialize();

    expect(callback).toHaveBeenCalledOnce();
    expect(auth.user()).toBe(user);
    expect(auth.isLoading()).toBe(false);
    expect(window.location.search).toBe('?view=changes');
    expect(window.location.hash).toBe('#review');
    expect(window.history.state).toEqual({ app: 'state' });
  });

  it('restores a saved session without replaying a callback', async () => {
    const user = new User({
      access_token: 'access-token',
      token_type: 'Bearer',
      expires_at: Math.floor(Date.now() / 1000) + 3600,
      profile: { sub: 'reviewer', iss: oidcSettings().authority, aud: oidcSettings().client_id, exp: 9999999999, iat: 1 },
    });
    window.history.replaceState(null, '', '/?view=changes#review');
    const restore = vi.spyOn(UserManager.prototype, 'getUser').mockResolvedValue(user);
    const callback = vi.spyOn(UserManager.prototype, 'signinCallback');
    const auth = new AuthenticationService();

    await auth.initialize();

    expect(restore).toHaveBeenCalled();
    expect(callback).not.toHaveBeenCalled();
    expect(auth.user()).toBe(user);
    expect(window.location.search).toBe('?view=changes');
  });

  const sessionUser = (access_token: string, expires_in: number, refresh_token?: string) => new User({
    access_token,
    refresh_token,
    token_type: 'Bearer',
    expires_at: Math.floor(Date.now() / 1000) + expires_in,
    profile: { sub: 'reviewer', iss: oidcSettings().authority, aud: oidcSettings().client_id, exp: 9999999999, iat: 1 },
  });
  const managerOf = (auth: AuthenticationService) => (auth as unknown as { manager: UserManager }).manager;

  it('uses the renewed access token after a background renewal', async () => {
    vi.spyOn(UserManager.prototype, 'getUser').mockResolvedValue(sessionUser('old-token', 3600));
    const auth = new AuthenticationService();
    await auth.initialize();

    await managerOf(auth).events.load(sessionUser('new-token', 3600));

    expect(auth.user()?.access_token).toBe('new-token');
  });

  it('renews an expired access token on page load when a refresh token exists', async () => {
    vi.spyOn(UserManager.prototype, 'getUser').mockResolvedValue(sessionUser('expired-token', -60, 'refresh-token'));
    const renew = vi.spyOn(UserManager.prototype, 'signinSilent').mockResolvedValue(sessionUser('renewed-token', 3600, 'refresh-token'));
    const auth = new AuthenticationService();

    await auth.initialize();

    expect(renew).toHaveBeenCalledOnce();
    expect(auth.user()?.access_token).toBe('renewed-token');
  });

  it('signs the user out when a renewal fails', async () => {
    vi.spyOn(UserManager.prototype, 'getUser').mockResolvedValue(sessionUser('old-token', 3600));
    const auth = new AuthenticationService();
    await auth.initialize();
    expect(auth.user()).not.toBeNull();

    (managerOf(auth).events as unknown as { _raiseSilentRenewError(error: Error): void })._raiseSilentRenewError(new Error('refused'));

    expect(auth.user()).toBeNull();
  });

  it('cleans protocol parameters without changing application navigation', () => {
    window.history.replaceState({ app: 'state' }, '', '/?code=single-use&state=login-state&error_description=denied&filter=ready#review');

    cleanOidcCallbackUrl();

    expect(window.location.search).toBe('?filter=ready');
    expect(window.location.hash).toBe('#review');
    expect(window.history.state).toEqual({ app: 'state' });
  });
});

describe('project bookmark authentication', () => {
  it('Sign in from a project bookmark: carries the return path in OIDC state', async () => {
    window.history.replaceState(null, '', '/projects/project-a');
    const redirect = vi.spyOn(UserManager.prototype, 'signinRedirect').mockResolvedValue();
    await new AuthenticationService().signIn();
    expect(redirect).toHaveBeenCalledWith({ state: { returnPath: '/projects/project-a' } });
  });

  it('restores the requested project after the login callback', async () => {
    const user = new User({ access_token: 'token', token_type: 'Bearer', expires_at: Math.floor(Date.now() / 1000) + 3600,
      profile: { sub: 'member', iss: 'issuer', aud: 'client', exp: 9999999999, iat: 1 }, userState: { returnPath: '/projects/project-a' } });
    vi.spyOn(UserManager.prototype, 'signinCallback').mockResolvedValue(user);
    window.history.replaceState(null, '', '/?code=callback&state=state');
    const auth = new AuthenticationService(); await auth.initialize();
    expect(auth.user()).toBe(user); expect(window.location.pathname).toBe('/projects/project-a');
  });

  it.each(['//evil.example/path', '/\\evil.example/path', 'https://evil.example'])('rejects an external return path: %s', async returnPath => {
    const user = new User({ access_token: 'token', token_type: 'Bearer', profile: { sub: 'member', iss: 'issuer', aud: 'client', exp: 9999999999, iat: 1 }, userState: { returnPath } });
    vi.spyOn(UserManager.prototype, 'signinCallback').mockResolvedValue(user);
    window.history.replaceState(null, '', '/?code=callback'); await new AuthenticationService().initialize();
    expect(window.location.pathname).toBe('/');
  });
});
