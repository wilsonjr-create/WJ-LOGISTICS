import { expect, test } from '@playwright/test';

test('renders both planned access paths and the local brand', async ({ page }) => {
  await page.goto('/login');

  await expect(page.getByRole('heading', { name: 'Intelligence in motion.' })).toBeVisible();

  await expect(page.getByRole('heading', { name: 'Secure Workspace' })).toBeVisible();

  await expect(page.getByRole('button', { name: 'Enter Live Demo' })).toBeDisabled();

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
