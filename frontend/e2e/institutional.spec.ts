import { expect, test } from '@playwright/test';

test('renders the institutional home with the optimized local hero', async ({ page }) => {
  const errors: string[] = [];
  page.on('pageerror', (error) => errors.push(error.message));

  await page.goto('/');

  await expect(page.getByRole('heading', { level: 1 })).toContainText(
    'Intelligent transport and logistics management.',
  );

  await expect(page.locator('.wj-hero-image')).toBeVisible();

  const dimensions = await page.locator('.wj-hero-image').evaluate((image: HTMLImageElement) => ({
    width: image.naturalWidth,
    height: image.naturalHeight,
  }));

  expect(dimensions).toEqual({ width: 1774, height: 887 });
  expect(errors).toEqual([]);
});

test('navigates independently through all institutional pages', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.goto('/');

  for (const [label, path, heading] of [
    ['Platform', '/platform', 'One platform. Connected operations.'],
    ['Solutions', '/solutions', 'Designed for transport operations.'],
    ['Technology', '/technology', 'Engineering behind the platform.'],
    ['About', '/about', 'Software engineering in motion.'],
    ['Home', '/', 'Intelligent transport and logistics management.'],
  ] as const) {
    await page.getByRole('navigation').getByRole('link', { name: label }).click();
    await expect(page).toHaveURL(new RegExp(`${path}$`));
    await expect(page.getByRole('heading', { level: 1 })).toHaveText(heading ?? '');
  }
});

test('persists Portuguese and Spanish across navigation and reload', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.goto('/');

  await page.getByRole('combobox', { name: 'Language' }).selectOption('pt');

  await expect(page.getByRole('heading', { level: 1 })).toContainText('Gestão inteligente');

  await page.getByRole('navigation').getByRole('link', { name: 'Tecnologia' }).click();

  await expect(page.locator('html')).toHaveAttribute('lang', 'pt');
  await expect(page.getByRole('heading', { level: 1 })).toHaveText(
    'A engenharia por trás da plataforma.',
  );

  await page.getByRole('combobox', { name: 'Idioma' }).selectOption('es');
  await page.reload();

  await expect(page.locator('html')).toHaveAttribute('lang', 'es');
  await expect(page.getByRole('heading', { level: 1 })).toHaveText(
    'La ingeniería detrás de la plataforma.',
  );
});

test('opens the demo information page without creating a fake session', async ({ page }) => {
  await page.goto('/');

  await page
    .locator('.wj-hero-actions')
    .getByRole('link', {
      name: 'Explore Live Demo',
    })
    .click();

  await expect(page).toHaveURL(/\/demo$/);

  await expect(page.getByRole('heading', { level: 1 })).toHaveText(
    'Explore the logistics experience.',
  );

  await expect(
    page.getByText(/isolated visitor environment is still in development/i),
  ).toBeVisible();
});

test('connects the institutional home to the existing secure workspace', async ({ page }) => {
  await page.goto('/');

  await page
    .locator('.wj-hero-actions')
    .getByRole('link', {
      name: 'Secure Workspace',
    })
    .click();

  await expect(page).toHaveURL(/\/login$/);
  await expect(page.getByLabel('Email address')).toBeVisible();
  await expect(page.getByLabel('Password', { exact: true })).toBeVisible();
});

test('supports mobile navigation and language selection', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await page.goto('/');

  await page.getByRole('button', { name: 'Menu' }).click();

  await page.getByRole('combobox', { name: 'Language' }).selectOption('pt');

  await page.getByRole('navigation').getByRole('link', { name: 'Plataforma' }).click();

  await expect(page).toHaveURL(/\/platform$/);
  await expect(page.locator('html')).toHaveAttribute('lang', 'pt');
});

for (const viewport of [
  { width: 390, height: 844 },
  { width: 768, height: 1024 },
  { width: 1280, height: 720 },
  { width: 1440, height: 900 },
  { width: 1920, height: 1080 },
]) {
  test(`fits institutional viewport ${viewport.width}x${viewport.height}`, async ({ page }) => {
    await page.setViewportSize(viewport);
    await page.goto('/');

    await expect(page.getByRole('heading', { level: 1 })).toBeVisible();

    const dimensions = await page.evaluate(() => ({
      viewport: document.documentElement.clientWidth,
      content: document.documentElement.scrollWidth,
    }));

    expect(dimensions.content).toBeLessThanOrEqual(dimensions.viewport);
  });
}
