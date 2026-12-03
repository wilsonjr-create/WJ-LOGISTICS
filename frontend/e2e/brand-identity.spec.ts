import { expect, test } from '@playwright/test';

for (const asset of ['/brand/wj-mark.svg', '/brand/wj-lockup.svg', '/favicon.svg']) {
  test(`serves a valid local vector asset: ${asset}`, async ({ page }) => {
    const response = await page.goto(asset);

    expect(response?.status()).toBe(200);
    expect(response?.headers()['content-type']).toContain('image/svg+xml');

    await expect(page.locator('svg')).toHaveCount(1);

    expect(await page.locator('svg').getAttribute('viewBox')).toBeTruthy();

    await expect(page.locator('script, foreignObject')).toHaveCount(0);
  });
}

test('uses the official transport brand in the application', async ({ page }) => {
  await page.goto('/foundation');

  const mark = page.getByRole('img', { name: 'WJ Logistics' });

  await expect(mark).toBeVisible();
  await expect(mark).toHaveAttribute('src', '/brand/wj-mark.svg');

  await expect
    .poll(() =>
      mark.evaluate((element) => {
        const image = element as HTMLImageElement;

        return image.complete && image.naturalWidth > 0;
      }),
    )
    .toBe(true);
});
