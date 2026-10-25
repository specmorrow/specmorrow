import { expect, test } from '@playwright/test';

const IDP = 'http://localhost:4300/mock-idp';

// The backend and the identity provider are stubbed in the browser, so the smoke suite needs neither.
test.beforeEach(async ({ page }) => {
  await page.route('**/runtime-config.js', (route) =>
    route.fulfill({
      contentType: 'text/javascript',
      body: `window.__SPECMORROW_CONFIG__ = ${JSON.stringify({ keycloakAuthority: IDP, keycloakClientId: 'specmorrow-web' })};`,
    }),
  );
  await page.route(`${IDP}/.well-known/openid-configuration`, (route) =>
    route.fulfill({
      json: {
        issuer: IDP,
        authorization_endpoint: `${IDP}/authorize`,
        token_endpoint: `${IDP}/token`,
        jwks_uri: `${IDP}/certs`,
        end_session_endpoint: `${IDP}/logout`,
      },
    }),
  );
  await page.route(`${IDP}/authorize**`, (route) =>
    route.fulfill({ contentType: 'text/html', body: '<h1>Sign in</h1>' }),
  );
});

test('an anonymous visitor sees the landing page and signs in at the identity provider', async ({ page }) => {
  await page.goto('/');
  await expect(page.getByRole('heading', { level: 1 })).toContainText('Make the change');
  await page.getByRole('button', { name: /Sign in to SpecMorrow/ }).click();
  await expect(page).toHaveURL(new RegExp(`^${IDP}/authorize`));
  await expect(page.getByRole('heading', { name: 'Sign in' })).toBeVisible();
});
