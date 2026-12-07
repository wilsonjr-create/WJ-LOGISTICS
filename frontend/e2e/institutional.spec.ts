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

test('navigates continuously through all institutional sections', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.goto('/');

  for (const [label, path, heading] of [
    ['Platform', '/#platform', 'One platform. Connected operations.'],
    ['Solutions', '/#solutions', 'Designed for transport operations.'],
    ['Technology', '/#technology', 'Engineering behind the platform.'],
    ['About', '/#about', 'Software engineering in motion.'],
    ['Home', '/#home', 'Intelligent transport and logistics management.'],
  ] as const) {
    await page.getByRole('navigation').getByRole('link', { name: label }).click();
    await expect(page).toHaveURL(new RegExp(`${path}$`));
    await expect(page.getByRole('heading', { name: heading, exact: true })).toBeInViewport();
  }
});

test('persists Portuguese and Spanish across navigation and reload', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.goto('/');

  await page.getByRole('button', { name: 'PT', exact: true }).click();

  await expect(page.getByRole('heading', { level: 1 })).toContainText('Gestão inteligente');

  await page.getByRole('navigation').getByRole('link', { name: 'Tecnologia' }).click();

  await expect(page.locator('html')).toHaveAttribute('lang', 'pt');
  await expect(
    page.getByRole('heading', {
      name: 'A engenharia por trás da plataforma.',
    }),
  ).toBeInViewport();

  await page.getByRole('button', { name: 'ES', exact: true }).click();
  await page.reload();

  await expect(page.locator('html')).toHaveAttribute('lang', 'es');
  await expect(
    page.getByRole('heading', {
      name: 'La ingeniería detrás de la plataforma.',
    }),
  ).toBeInViewport();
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

  await page.getByRole('button', { name: 'PT', exact: true }).click();

  await page.getByRole('navigation').getByRole('link', { name: 'Plataforma' }).click();

  await expect(page).toHaveURL(/\/#platform$/);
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

test('keeps the same document during institutional navigation', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.goto('/');

  const initialDocument = await page.evaluate(() => performance.timeOrigin);

  await page
    .getByRole('navigation')
    .getByRole('link', {
      name: 'Technology',
    })
    .click();

  await expect(page.locator('#technology-heading')).toBeInViewport();

  expect(await page.evaluate(() => performance.timeOrigin)).toBe(initialDocument);

  await expect(
    page.getByRole('navigation').getByRole('link', {
      name: 'Technology',
    }),
  ).toHaveAttribute('aria-current', 'location');

  await page.locator('#about').scrollIntoViewIfNeeded();

  await expect(
    page.getByRole('navigation').getByRole('link', {
      name: 'About',
    }),
  ).toHaveAttribute('aria-current', 'location');
});

test('loads the four approved photographs and removes numbered topics', async ({ page }) => {
  await page.goto('/');

  for (const section of ['platform', 'solutions', 'technology', 'about']) {
    const image = page.locator(`#${section} img`);
    await page.locator(`#${section} .wj-editorial-visual`).scrollIntoViewIfNeeded();

    await expect
      .poll(() => image.evaluate((element: HTMLImageElement) => element.naturalWidth))
      .toBe(1672);

    await expect(image).toHaveAttribute('loading', 'lazy');
  }

  await expect(page.locator('.wj-topic-number')).toHaveCount(0);
});

test('supports reduced motion and direct section links', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('/#technology');

  await expect(page.locator('#technology-heading')).toBeInViewport();
  await expect(page.locator('html')).toHaveCSS('scroll-behavior', 'auto');
});

test('preserves static high-quality photography with premium styling', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.emulateMedia({ reducedMotion: 'no-preference' });
  await page.goto('/');

  await expect(page.locator('video')).toHaveCount(0);
  await expect(page.locator('.wj-motion-toggle')).toHaveCount(0);

  const hero = page.locator('.wj-hero-image');

  await expect(hero).toHaveCSS('animation-name', 'none');
  await expect(hero).toHaveCSS('transform', 'none');
  await expect(hero).toHaveAttribute('src', '/brand/wj-hero.webp');

  for (const section of ['platform', 'solutions', 'technology', 'about']) {
    const image = page.locator(`#${section} img`);

    await expect(image).toHaveCSS('animation-name', 'none');
    await expect(image).toHaveCSS('transform', 'none');
  }

  const action = page.locator('.wj-hero-actions .wj-site-primary');

  await action.hover();

  await expect(action).toHaveCSS('translate', '0px -2px');
});

test('honors reduced motion in the premium interface', async ({ page }) => {
  await page.setViewportSize({ width: 1920, height: 1080 });
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('/');

  await expect(page.locator('.wj-premium-intro')).toHaveCSS('animation-name', 'none');

  await expect(page.locator('.wj-premium-intro')).toHaveCSS('opacity', '1');

  for (const element of await page.locator('.wj-premium-reveal').all()) {
    await expect(element).toHaveCSS('animation-name', 'none');
    await expect(element).toHaveCSS('opacity', '1');
  }

  const action = page.locator('.wj-hero-actions .wj-site-primary');

  await action.hover();

  await expect(action).toHaveCSS('translate', 'none');
});
