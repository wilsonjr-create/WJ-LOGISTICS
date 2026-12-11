import { useEffect, useId, useRef, useState } from 'react';
import type { KeyboardEvent } from 'react';
import { Button } from '../../shared/components/Button';

const formats = [
  { value: 'csv', label: 'CSV' },
  { value: 'pdf', label: 'PDF' },
  { value: 'excel', label: 'Excel (.xlsx)' },
] as const;

export type HistoryExportFormat = (typeof formats)[number]['value'];

export function DemoHistoryExportMenu({
  label,
  busyLabel,
  disabled,
  busy,
  onExport,
}: {
  label: string;
  busyLabel: string;
  disabled: boolean;
  busy: boolean;
  onExport: (format: HistoryExportFormat) => void;
}) {
  const triggerId = useId();
  const menuId = useId();
  const root = useRef<HTMLDivElement>(null);
  const items = useRef<(HTMLButtonElement | null)[]>([]);
  const initialItem = useRef(0);
  const [open, setOpen] = useState(false);
  const visible = open && !disabled && !busy;

  useEffect(() => {
    if (!visible) return;
    items.current[initialItem.current]?.focus();
    function closeOnOutsideClick(event: PointerEvent) {
      if (event.target instanceof Node && !root.current?.contains(event.target)) setOpen(false);
    }
    document.addEventListener('pointerdown', closeOnOutsideClick);
    return () => document.removeEventListener('pointerdown', closeOnOutsideClick);
  }, [visible]);

  function openMenu(index: number) {
    if (disabled || busy) return;
    initialItem.current = index;
    setOpen(true);
  }

  function closeAndFocusTrigger() {
    root.current?.querySelector<HTMLButtonElement>('button')?.focus();
    setOpen(false);
  }

  function navigate(event: KeyboardEvent<HTMLDivElement>) {
    const focused = items.current.findIndex((item) => item === document.activeElement);
    let next: number;
    switch (event.key) {
      case 'ArrowDown':
        next = (focused + 1) % formats.length;
        break;
      case 'ArrowUp':
        next = (focused + formats.length - 1) % formats.length;
        break;
      case 'Home':
        next = 0;
        break;
      case 'End':
        next = formats.length - 1;
        break;
      case 'Escape':
        event.preventDefault();
        closeAndFocusTrigger();
        return;
      case 'Tab':
        closeAndFocusTrigger();
        return;
      default:
        return;
    }
    event.preventDefault();
    items.current[next]?.focus();
  }

  return (
    <div
      ref={root}
      className="relative ml-auto"
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget)) setOpen(false);
      }}
    >
      <Button
        id={triggerId}
        variant="secondary"
        disabled={disabled}
        aria-disabled={busy || undefined}
        aria-haspopup="menu"
        aria-expanded={visible}
        aria-controls={visible ? menuId : undefined}
        onClick={() => {
          if (visible) setOpen(false);
          else openMenu(0);
        }}
        onKeyDown={(event) => {
          if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
            event.preventDefault();
            openMenu(event.key === 'ArrowUp' ? formats.length - 1 : 0);
          }
        }}
      >
        {busy ? busyLabel : label}
        <span aria-hidden="true" className="size-2 rotate-45 border-r border-b border-current" />
      </Button>
      {visible && (
        <div
          id={menuId}
          role="menu"
          aria-labelledby={triggerId}
          className="absolute end-0 z-20 mt-2 min-w-40 rounded-wj-control border border-wj-border-strong bg-wj-panel p-1 shadow-lg"
          onKeyDown={navigate}
        >
          {formats.map(({ value, label: optionLabel }, index) => (
            <button
              key={value}
              ref={(node) => {
                items.current[index] = node;
              }}
              type="button"
              role="menuitem"
              tabIndex={-1}
              className="block min-h-11 w-full cursor-pointer rounded-md px-3 text-left text-sm font-medium text-wj-text hover:bg-wj-elevated focus-visible:bg-wj-elevated focus-visible:outline-2 focus-visible:outline-wj-steel"
              onClick={() => {
                closeAndFocusTrigger();
                onExport(value);
              }}
            >
              {optionLabel}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
