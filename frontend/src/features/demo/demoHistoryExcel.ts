import writeExcelFile from 'write-excel-file/browser';
import type { Row } from 'write-excel-file/browser';
import type { DemoDelivery } from './demoWorkspace';

export function createDemoHistoryExcel(
  sheet: string,
  headers: readonly [string, string, string, string],
  deliveries: readonly DemoDelivery[],
  arrivals: ReadonlyMap<string, string | null>,
) {
  const header: Row = headers.map((value) => ({
    type: String,
    value,
    fontWeight: 'bold',
    color: '#142c3d',
    backgroundColor: '#dceaf4',
    alignVertical: 'center',
    height: 24,
  }));
  const rows = deliveries.map(({ id, reference, origin, destination }): Row => {
    const arrival = arrivals.get(id);
    return [
      { type: String, value: reference },
      { type: String, value: origin },
      { type: String, value: destination },
      arrival ? { type: Date, value: new Date(arrival), format: 'yyyy-mm-dd hh:mm:ss.000' } : null,
    ];
  });
  return writeExcelFile([header, ...rows], {
    sheet,
    columns: [{ width: 22 }, { width: 22 }, { width: 22 }, { width: 29 }],
    stickyRowsCount: 1,
  }).toBlob();
}
