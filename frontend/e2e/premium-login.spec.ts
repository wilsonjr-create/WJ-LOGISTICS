import { expect, test } from '@playwright/test';

test('renders both planned access paths and the local brand', async ({ page }) => {
  await page.goto('/login');

  await expect(page.getByRole('heading', { name: 'Intelligence in motion.' })).toBeVisible();

  await expect(page.getByRole('heading', { name: 'Secure Workspace' })).toBeVisible();

  await expect(page.getByRole('link', { name: 'Explore Live Demo' })).toHaveAttribute(
    'href',
    '/demo',
  );

  await expect(page.getByRole('img')).toBeVisible();

  expect(
    await page
      .getByRole('img')
      .evaluate((image: HTMLImageElement) => image.complete && image.naturalWidth > 0),
  ).toBe(true);
});

test('toggles password visibility using the actual browser', async ({ page }) => {
  await page.goto('/login');

  const password = page.getByLabel('Password', { exact: true });

  await password.fill('synthetic-browser-password');
  await expect(password).toHaveAttribute('type', 'password');

  await page.getByRole('button', { name: 'Show password' }).click();
  await expect(password).toHaveAttribute('type', 'text');

  await page.getByRole('button', { name: 'Hide password' }).click();
  await expect(password).toHaveAttribute('type', 'password');
});

test('does not dispatch authentication on initial navigation', async ({ page }) => {
  const requests: string[] = [];
  const errors: string[] = [];

  page.on('request', (request) => {
    if (request.url().includes('/api/v1/auth/')) {
      requests.push(request.url());
    }
  });

  page.on('pageerror', (error) => errors.push(error.message));

  await page.goto('/login');

  await expect(page.getByRole('button', { name: 'Sign in to workspace' })).toBeEnabled();

  expect(requests).toEqual([]);
  expect(errors).toEqual([]);
});

for (const viewport of [
  { width: 390, height: 844 },
  { width: 1280, height: 720 },
  { width: 1440, height: 900 },
  { width: 1920, height: 1080 },
]) {
  test(`fits login viewport ${viewport.width}x${viewport.height}`, async ({ page }) => {
    await page.setViewportSize(viewport);
    await page.goto('/login');

    await expect(page.getByRole('main')).toBeVisible();

    const dimensions = await page.evaluate(() => ({
      viewport: document.documentElement.clientWidth,
      content: document.documentElement.scrollWidth,
    }));

    expect(dimensions.content).toBeLessThanOrEqual(dimensions.viewport);

    await expect(page.getByLabel('Email address')).toBeVisible();
    await expect(page.getByLabel('Password', { exact: true })).toBeVisible();
  });
}

test('shares language preferences with the institutional experience', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.goto('/');
  await page.getByRole('button', { name: 'PT', exact: true }).click();
  await page.locator('.wj-hero-actions').getByRole('link', { name: 'Área Segura' }).click();

  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Área Segura');
  await expect(page.getByLabel('Senha', { exact: true })).toBeVisible();

  await page.getByRole('button', { name: 'ES', exact: true }).click();
  await expect(page.getByLabel('Contraseña', { exact: true })).toBeVisible();

  await page.reload();
  await expect(page.locator('html')).toHaveAttribute('lang', 'es');

  await page.getByRole('link', { name: 'Inicio', exact: true }).click();
  await expect(page.locator('html')).toHaveAttribute('lang', 'es');
  await expect(page).toHaveURL(/\/#home$/);
});

test('uses the optimized original photograph and accessible login form', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.goto('/login');

  const photo = page.locator('.wj-workspace-photo');
  await expect(photo).toHaveAttribute('src', '/brand/wj-hero.webp');
  await expect
    .poll(() => photo.evaluate((image: HTMLImageElement) => image.naturalWidth))
    .toBe(1774);
  await expect(page.getByRole('heading', { level: 1 })).toHaveText('Secure Workspace');
  await expect(page.locator('video')).toHaveCount(0);
  await expect(page.locator('input[type="password"]')).toHaveAttribute(
    'autocomplete',
    'current-password',
  );
});

test('routes demo visitors to availability information only', async ({ page }) => {
  await page.goto('/login');
  await page.getByRole('link', { name: 'Explore Live Demo' }).click();
  await expect(page).toHaveURL(/\/demo$/);
  await expect(page.getByRole('heading', { level: 1 })).toHaveText(
    'Explore the logistics experience.',
  );
});
