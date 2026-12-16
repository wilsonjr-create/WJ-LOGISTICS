import { useEffect, useId, useRef, useState } from 'react';
import type { Language } from '../institutional/content';
import { EnterpriseIcon } from './EnterpriseIcon';
import { enterpriseLanguages } from './enterpriseLocale';

export function EnterpriseLanguageSelector({
  language,
  label,
  onChange,
}: {
  language: Language;
  label: string;
  onChange: (value: Language) => void;
}) {
  const [open, setOpen] = useState(false);
  const root = useRef<HTMLDivElement>(null);
  const trigger = useRef<HTMLButtonElement>(null);
  const optionsId = useId();
  const current =
    enterpriseLanguages.find((item) => item.code === language) ?? enterpriseLanguages[1];

  useEffect(() => {
    if (!open) return;
    const closeOutside = (event: PointerEvent) => {
      if (event.target instanceof Node && !root.current?.contains(event.target)) setOpen(false);
    };
    document.addEventListener('pointerdown', closeOutside);
    return () => document.removeEventListener('pointerdown', closeOutside);
  }, [open]);

  function close() {
    setOpen(false);
    trigger.current?.focus();
  }

  return (
    <div
      ref={root}
      className="wj-e-language wj-e-language-popover"
      onKeyDown={(event) => {
        if (event.key === 'Escape' && open) {
          event.stopPropagation();
          close();
        }
      }}
      onBlur={(event) => {
        if (event.relatedTarget && !event.currentTarget.contains(event.relatedTarget))
          setOpen(false);
      }}
    >
      <button
        ref={trigger}
        type="button"
        className="wj-e-language-trigger"
        aria-label={label + ': ' + current.label}
        aria-expanded={open}
        aria-controls={optionsId}
        onClick={() => setOpen((value) => !value)}
      >
        <EnterpriseIcon name="globe" />
        <span>{current.label}</span>
        <EnterpriseIcon name="chevron" />
      </button>
      {open && (
        <div id={optionsId} role="group" aria-label={label} className="wj-e-language-options">
          {enterpriseLanguages.map((item) => (
            <button
              type="button"
              key={item.code}
              lang={item.code}
              aria-label={item.short + ' ' + item.label}
              aria-pressed={language === item.code}
              onClick={() => {
                onChange(item.code);
                close();
              }}
            >
              <span className="wj-e-language-code">{item.short}</span>
              <span>{item.label}</span>
              {language === item.code && <EnterpriseIcon name="check" />}
            </button>
          ))}
        </div>
      )}
    </div>
  );
}
