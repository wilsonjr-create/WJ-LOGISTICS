import type { ReactNode } from 'react';

type StatusTone = 'neutral' | 'success' | 'warning' | 'critical' | 'info';

interface StatusBadgeProps {
  tone?: StatusTone;
  children: ReactNode;
}

const tones: Record<StatusTone, string> = {
  neutral: 'text-wj-muted bg-wj-surface',
  success: 'text-wj-success bg-wj-success/10',
  warning: 'text-wj-warning bg-wj-warning/10',
  critical: 'text-wj-critical bg-wj-critical/10',
  info: 'text-wj-info bg-wj-info/10',
};

export function StatusBadge({ tone = 'neutral', children }: StatusBadgeProps) {
  return (
    <span
      className={`inline-flex items-center gap-1.5 rounded-wj-badge px-2 py-1 text-xs font-medium ${tones[tone]}`}
    >
      <span aria-hidden="true" className="size-1.5 rounded-full bg-current" />
      {children}
    </span>
  );
}
