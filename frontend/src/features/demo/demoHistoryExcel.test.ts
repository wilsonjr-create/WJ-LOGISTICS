import { beforeEach, describe, expect, it, vi } from 'vitest';
import type { DemoDelivery } from './demoWorkspace';
import { createDemoHistoryExcel } from './demoHistoryExcel';

const writer = vi.hoisted(() => ({
  write: vi.fn(),
  toBlob: vi.fn<() => Promise<Blob>>(),
}));

vi.mock('write-excel-file/browser', () => ({ default: writer.write }));

const headers = ['Código', 'Origem', 'Destino', 'Chegada (UTC)'] as const;

beforeEach(() => {
  writer.write.mockReset();
  writer.toBlob.mockReset();
  writer.write.mockReturnValue({ toBlob: writer.toBlob });
});

describe('Excel history export', () => {
  it('preserves displayed order and text, serializes recorded arrivals and leaves unknown arrivals blank', async () => {
    const deliveries: DemoDelivery[] = [
      {
        id: 'latest',
        reference: '=SUM(A1:A2)',
        origin: 'Córdoba',
        destination: 'Valencia, "Centro"',
        status: 'DELIVERED',
      },
      {
        id: 'unrecorded',
        reference: 'WJ-02',
        origin: '+Santa Cruz',
        destination: 'Málaga',
        status: 'DELIVERED',
      },
      {
        id: 'missing',
        reference: 'WJ-03',
        origin: 'Madrid',
        destination: 'Vigo',
        status: 'DELIVERED',
      },
    ];
    const arrivals = new Map<string, string | null>([
      ['latest', '2026-12-14T11:22:33.456-03:00'],
      ['unrecorded', null],
    ]);
    const file = new Blob(['spreadsheet'], {
      type: 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
    });
    writer.toBlob.mockResolvedValueOnce(file);

    await expect(createDemoHistoryExcel('Histórico', headers, deliveries, arrivals)).resolves.toBe(
      file,
    );

    expect(writer.write).toHaveBeenCalledExactlyOnceWith(
      [
        headers.map((value) => expect.objectContaining({ type: String, value })),
        [
          { type: String, value: '=SUM(A1:A2)' },
          { type: String, value: 'Córdoba' },
          { type: String, value: 'Valencia, "Centro"' },
          {
            type: Date,
            value: new Date('2026-12-14T14:22:33.456Z'),
            format: 'yyyy-mm-dd hh:mm:ss.000',
          },
        ],
        [
          { type: String, value: 'WJ-02' },
          { type: String, value: '+Santa Cruz' },
          { type: String, value: 'Málaga' },
          null,
        ],
        [
          { type: String, value: 'WJ-03' },
          { type: String, value: 'Madrid' },
          { type: String, value: 'Vigo' },
          null,
        ],
      ],
      expect.objectContaining({ sheet: 'Histórico', stickyRowsCount: 1 }),
    );
    expect(writer.toBlob).toHaveBeenCalledTimes(1);
  });

  it('exports only the localized header when the selected history is empty', async () => {
    writer.toBlob.mockResolvedValueOnce(new Blob());
    await createDemoHistoryExcel('Histórico', headers, [], new Map());

    expect(writer.write).toHaveBeenCalledExactlyOnceWith(
      [headers.map((value) => expect.objectContaining({ type: String, value }))],
      expect.objectContaining({ sheet: 'Histórico', stickyRowsCount: 1 }),
    );
  });

  it('propagates file generation failures so the interface can report an unsuccessful export', async () => {
    const failure = new Error('Spreadsheet generation failed');
    writer.toBlob.mockRejectedValueOnce(failure);
    await expect(createDemoHistoryExcel('History', headers, [], new Map())).rejects.toBe(failure);
  });
});
