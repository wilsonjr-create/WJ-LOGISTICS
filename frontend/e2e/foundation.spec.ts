import { expect, test } from '@playwright/test';

test('renders the application identity and accessible structure', async ({ page }) => {
  const response = await page.goto('/foundation');

  expect(response?.status()).toBe(200);

  await expect(page).toHaveTitle('WJ Logistics');

  await expect(page.getByRole('heading', { level: 1, name: 'WJ Logistics' })).toBeVisible();

  await expect(page.getByRole('main')).toBeVisible();

  await expect(page.getByRole('status')).toHaveText('Application foundation initialized.');

  await expect(page.getByRole('button')).toHaveCount(0);
  await expect(page.getByRole('link')).toHaveCount(0);
});

test('applies the actual graphite visual foundation', async ({ page }) => {
  await page.goto('/foundation');

  await expect(page.locator('html')).toHaveCSS('background-color', 'rgb(17, 20, 25)');

  await expect(page.locator('section')).toHaveCSS('background-color', 'rgb(25, 29, 35)');

  await expect(page.getByRole('heading', { level: 1 })).toHaveCSS('color', 'rgb(231, 235, 240)');

  await expect(page.getByRole('main')).toHaveCSS('display', 'flex');
});

test('renders without browser errors or external requests', async ({ page, baseURL }) => {
  const errors: string[] = [];
  const externalRequests: string[] = [];

  const origin = new URL(baseURL ?? '').origin;

  page.on('pageerror', (error) => {
    errors.push(error.message);
  });

  page.on('console', (message) => {
    if (message.type() === 'error') {
      errors.push(message.text());
    }
  });

  page.on('requestfailed', (request) => {
    errors.push(`${request.url()}: ${request.failure()?.errorText}`);
  });

  page.on('response', (response) => {
    if (response.status() >= 400) {
      errors.push(`${response.status()}: ${response.url()}`);
    }
  });

  page.on('request', (request) => {
    const url = new URL(request.url());

    if ((url.protocol === 'http:' || url.protocol === 'https:') && url.origin !== origin) {
      externalRequests.push(request.url());
    }
  });

  await page.goto('/foundation', { waitUntil: 'load' });

  await expect(page.getByRole('status')).toBeVisible();

  expect(errors).toEqual([]);
  expect(externalRequests).toEqual([]);
});

for (const viewport of [
  { width: 1280, height: 720 },
  { width: 1440, height: 900 },
  { width: 1920, height: 1080 },
]) {
  test(`fits desktop viewport ${viewport.width}x${viewport.height}`, async ({ page }) => {
    await page.setViewportSize(viewport);
    await page.goto('/foundation');

    const heading = page.getByRole('heading', {
      level: 1,
      name: 'WJ Logistics',
    });

    await expect(heading).toBeInViewport();

    const hasOverflow = await page.evaluate(
      () => document.documentElement.scrollWidth > window.innerWidth,
    );

    expect(hasOverflow).toBe(false);
  });
}
