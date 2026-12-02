import type { ReactNode } from 'react';

interface PanelProps {
  labelledBy: string;
  children: ReactNode;
  className?: string;
}

export function Panel({ labelledBy, children, className = '' }: PanelProps) {
  return (
    <section
      aria-labelledby={labelledBy}
      className={`rounded-wj-panel border border-wj-border bg-wj-panel shadow-wj-panel ${className}`}
    >
      {children}
    </section>
  );
}
