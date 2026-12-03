import { expect, test } from '@playwright/test';

test('loads the local vector brand asset', async ({ page }) => {
  await page.goto('/foundation');

  const mark = page.getByRole('img', { name: 'WJ Logistics' });

  await expect(mark).toBeVisible();

  await expect
    .poll(() =>
      mark.evaluate((element) => {
        const image = element as HTMLImageElement;

        return image.complete && image.naturalWidth > 0;
      }),
    )
    .toBe(true);
});

test('exposes the graphite panel as an accessible region', async ({ page }) => {
  await page.goto('/foundation');

  const panel = page.getByRole('region', { name: 'WJ Logistics' });

  await expect(panel).toBeVisible();
  await expect(panel).toHaveCSS('background-color', 'rgb(25, 29, 35)');
  await expect(panel).toHaveCSS('border-radius', '10px');
});

test('provides the shared semantic color tokens', async ({ page }) => {
  await page.goto('/foundation');

  const colors = await page.evaluate(() => {
    const style = getComputedStyle(document.documentElement);

    return {
      steel: style.getPropertyValue('--color-wj-steel').trim(),
      success: style.getPropertyValue('--color-wj-success').trim(),
      warning: style.getPropertyValue('--color-wj-warning').trim(),
      critical: style.getPropertyValue('--color-wj-critical').trim(),
    };
  });

  expect(colors).toEqual({
    steel: '#879eb4',
    success: '#72a68d',
    warning: '#c5a36a',
    critical: '#c77979',
  });
});

test('honors reduced-motion preferences', async ({ page }) => {
  await page.emulateMedia({ reducedMotion: 'reduce' });
  await page.goto('/foundation');

  await expect(page.getByRole('main')).toHaveCSS('animation-duration', '1e-05s');
});
