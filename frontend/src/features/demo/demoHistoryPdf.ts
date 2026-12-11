import { PDFDocument, PageSizes, rgb, StandardFonts } from 'pdf-lib';
import type { DemoDelivery } from './demoWorkspace';

const margin = 42;
const columnStep = 116;
const rowHeight = 29;
const rowsPerPage = 20;
const ink = rgb(0.11, 0.18, 0.25);
const heading = rgb(0.06, 0.15, 0.23);
const muted = rgb(0.29, 0.37, 0.45);
const stripe = rgb(0.96, 0.97, 0.98);
const divider = rgb(0.86, 0.9, 0.93);

export async function createDemoHistoryPdf(
  title: string,
  headers: readonly [string, string, string, string],
  deliveries: readonly DemoDelivery[],
  arrivals: ReadonlyMap<string, string | null>,
) {
  const pdf = await PDFDocument.create();
  const regular = await pdf.embedFont(StandardFonts.Helvetica);
  const bold = await pdf.embedFont(StandardFonts.HelveticaBold);
  pdf.setTitle(title);
  pdf.setCreator('WJ Logistics Live Demo');
  const pageCount = Math.ceil(deliveries.length / rowsPerPage);

  for (let index = 0; index < pageCount; index++) {
    const page = pdf.addPage(PageSizes.A4);
    const { width, height } = page.getSize();
    const tableWidth = width - 2 * margin;
    const tableTop = height - 148;
    page.drawRectangle({ x: 0, y: height - 120, width, height: 120, color: heading });
    page.drawText('WJ LOGISTICS  /  LIVE DEMO', {
      x: margin,
      y: height - 50,
      font: bold,
      size: 10,
      color: rgb(0.62, 0.84, 0.98),
    });
    page.drawText(title, {
      x: margin,
      y: height - 88,
      font: bold,
      size: 23,
      color: rgb(1, 1, 1),
    });

    page.drawRectangle({
      x: margin,
      y: tableTop - 23,
      width: tableWidth,
      height: 29,
      color: divider,
    });
    headers.forEach((label, column) => {
      page.drawText(label, {
        x: margin + 12 + column * columnStep,
        y: tableTop - 12,
        font: bold,
        size: 10,
        color: ink,
      });
    });
    const rows = deliveries.slice(index * rowsPerPage, (index + 1) * rowsPerPage);
    rows.forEach(({ id, reference, origin, destination }, row) => {
      const rowTop = tableTop - 23 - row * rowHeight;
      if (row % 2 === 0) {
        page.drawRectangle({
          x: margin,
          y: rowTop - rowHeight,
          width: tableWidth,
          height: rowHeight,
          color: stripe,
        });
      }
      const cells = [reference, origin, destination, arrivals.get(id) ?? ''];
      cells.forEach((text, column) => {
        page.drawText(text, {
          x: margin + 12 + column * columnStep,
          y: rowTop - 18,
          font: column === 0 ? bold : regular,
          size: column === 3 ? 9 : 10,
          color: ink,
        });
      });
    });
    page.drawLine({
      start: { x: margin, y: 55 },
      end: { x: width - margin, y: 55 },
      thickness: 0.8,
      color: divider,
    });
    const pageNumber = index + 1 + ' / ' + pageCount;
    page.drawText(pageNumber, {
      x: width - margin - regular.widthOfTextAtSize(pageNumber, 10),
      y: 37,
      size: 10,
      font: regular,
      color: muted,
    });
  }

  return pdf.save();
}
