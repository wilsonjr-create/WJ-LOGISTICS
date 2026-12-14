import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { DemoHistoryExportMenu } from './DemoHistoryExportMenu';
import type { HistoryExportFormat } from './DemoHistoryExportMenu';

function fixture({ disabled = false, busy = false } = {}) {
  const onExport = vi.fn<(format: HistoryExportFormat) => void>();
  render(
    <>
      <DemoHistoryExportMenu
        label="Export history"
        busyLabel="Preparing export"
        disabled={disabled}
        busy={busy}
        onExport={onExport}
      />
      <button type="button">Outside menu</button>
    </>,
  );
  return {
    onExport,
    trigger: screen.getByRole('button', { name: busy ? 'Preparing export' : 'Export history' }),
  };
}

describe('history export menu', () => {
  it.each([
    ['CSV', 'csv'],
    ['PDF', 'pdf'],
    ['Excel (.xlsx)', 'excel'],
  ] as const)('exports %s once and returns focus to the trigger', (label, format) => {
    const { trigger, onExport } = fixture();
    fireEvent.click(trigger);

    const menu = screen.getByRole('menu', { name: 'Export history' });
    expect(trigger).toHaveAttribute('aria-expanded', 'true');
    expect(trigger).toHaveAttribute('aria-controls', menu.id);
    expect(screen.getByRole('menuitem', { name: 'CSV' })).toHaveFocus();

    fireEvent.click(screen.getByRole('menuitem', { name: label }));

    expect(onExport).toHaveBeenCalledExactlyOnceWith(format);
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    expect(trigger).toHaveAttribute('aria-expanded', 'false');
    expect(trigger).toHaveFocus();
  });

  it('supports keyboard opening, wrapped arrow navigation, Home, End and Escape', () => {
    const { trigger, onExport } = fixture();
    fireEvent.keyDown(trigger, { key: 'ArrowUp' });
    const csv = screen.getByRole('menuitem', { name: 'CSV' });
    const excel = screen.getByRole('menuitem', { name: 'Excel (.xlsx)' });
    expect(excel).toHaveFocus();

    fireEvent.keyDown(excel, { key: 'ArrowDown' });
    expect(csv).toHaveFocus();
    fireEvent.keyDown(csv, { key: 'ArrowUp' });
    expect(excel).toHaveFocus();
    fireEvent.keyDown(excel, { key: 'Home' });
    expect(csv).toHaveFocus();
    fireEvent.keyDown(csv, { key: 'End' });
    expect(excel).toHaveFocus();
    fireEvent.keyDown(excel, { key: 'Escape' });

    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();
    expect(onExport).not.toHaveBeenCalled();

    fireEvent.keyDown(trigger, { key: 'ArrowDown' });
    expect(screen.getByRole('menuitem', { name: 'CSV' })).toHaveFocus();
  });

  it('leaves unrelated keys alone and closes on Tab without selecting a format', () => {
    const { trigger, onExport } = fixture();
    fireEvent.keyDown(trigger, { key: 'x' });
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    fireEvent.click(trigger);
    const csv = screen.getByRole('menuitem', { name: 'CSV' });
    fireEvent.keyDown(csv, { key: 'x' });
    expect(csv).toHaveFocus();
    expect(screen.getByRole('menu')).toBeInTheDocument();

    expect(fireEvent.keyDown(csv, { key: 'Tab' })).toBe(true);
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    expect(trigger).toHaveFocus();
    expect(onExport).not.toHaveBeenCalled();
  });

  it('keeps internal pointer interactions open and closes on an outside pointer or trigger', () => {
    const { trigger, onExport } = fixture();
    fireEvent.click(trigger);
    fireEvent.pointerDown(screen.getByRole('menuitem', { name: 'PDF' }));
    expect(screen.getByRole('menu')).toBeInTheDocument();
    fireEvent.pointerDown(screen.getByRole('button', { name: 'Outside menu' }));
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();

    fireEvent.click(trigger);
    expect(screen.getByRole('menu')).toBeInTheDocument();
    fireEvent.click(trigger);
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    expect(onExport).not.toHaveBeenCalled();
  });

  it('closes when keyboard focus leaves the export controls', () => {
    const { trigger, onExport } = fixture();
    fireEvent.click(trigger);
    const outside = screen.getByRole('button', { name: 'Outside menu' });
    fireEvent.blur(screen.getByRole('menuitem', { name: 'CSV' }), { relatedTarget: outside });
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    expect(onExport).not.toHaveBeenCalled();
  });

  it.each([
    { name: 'disabled', disabled: true, busy: false },
    { name: 'already exporting', disabled: false, busy: true },
  ])('prevents export while $name', ({ disabled, busy }) => {
    const { trigger, onExport } = fixture({ disabled, busy });
    if (disabled) expect(trigger).toBeDisabled();
    if (busy) expect(trigger).toHaveAttribute('aria-disabled', 'true');
    fireEvent.click(trigger);
    fireEvent.keyDown(trigger, { key: 'ArrowDown' });
    expect(screen.queryByRole('menu')).not.toBeInTheDocument();
    expect(onExport).not.toHaveBeenCalled();
  });
});
