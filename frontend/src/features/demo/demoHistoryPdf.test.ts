import { PageSizes, PDFDocument } from 'pdf-lib';
import { expect, it } from 'vitest';
import { createDemoHistoryPdf } from './demoHistoryPdf';
import type { DemoDelivery } from './demoWorkspace';

it('creates readable A4 pages for a history that exceeds one page', async () => {
  const deliveries = Array.from({ length: 21 }, (_, index): DemoDelivery => ({
    id: String(index),
    reference: 'WJ-00000000-' + String(index + 1).padStart(2, '0'),
    origin: 'Córdoba',
    destination: 'Málaga',
    status: 'DELIVERED',
  }));
  const title = 'Histórico de entregas concluídas';
  const pdf = await createDemoHistoryPdf(
    title,
    ['Código', 'Origem', 'Destino', 'Chegada (UTC)'],
    deliveries,
    new Map([['0', '2026-12-11T02:58:00.000Z']]),
  );
  const document = await PDFDocument.load(pdf);

  expect(document.getTitle()).toBe(title);
  expect(document.getPageCount()).toBe(2);
  for (const page of document.getPages()) {
    expect(page.getSize()).toEqual({ width: PageSizes.A4[0], height: PageSizes.A4[1] });
  }
});
