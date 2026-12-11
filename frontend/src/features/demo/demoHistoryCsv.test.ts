import { expect, it } from 'vitest';
import { serializeDemoHistoryCsv } from './demoHistoryCsv';
import type { DemoDelivery } from './demoWorkspace';

it('exports the supplied order, escapes CSV values, and leaves unrecorded arrivals blank', () => {
  const deliveries: DemoDelivery[] = [
    {
      id: 'recent',
      reference: 'WJ-00000000-02',
      origin: 'Córdoba',
      destination: 'Valencia, "Centro"',
      status: 'DELIVERED',
    },
    {
      id: 'earlier',
      reference: 'WJ-00000000-01',
      origin: '+Santa Cruz',
      destination: 'Vigo',
      status: 'DELIVERED',
    },
  ];
  const arrivals = new Map([['recent', '2026-12-11T02:58:00.000Z']]);

  expect(
    serializeDemoHistoryCsv(['Código', 'Origem', 'Destino', 'Chegada (UTC)'], deliveries, arrivals),
  ).toBe(
    '\uFEFF"Código","Origem","Destino","Chegada (UTC)"\r\n' +
      '"WJ-00000000-02","Córdoba","Valencia, ""Centro""","2026-12-11T02:58:00.000Z"\r\n' +
      '"WJ-00000000-01","\'+Santa Cruz","Vigo",""\r\n',
  );
});
