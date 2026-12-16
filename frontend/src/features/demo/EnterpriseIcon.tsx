import type { ReactNode } from 'react';

type IconName =
  | 'overview'
  | 'tracking'
  | 'deliveries'
  | 'fleet'
  | 'history'
  | 'analytics'
  | 'exit'
  | 'pin'
  | 'calendar'
  | 'done'
  | 'search'
  | 'globe'
  | 'chevron'
  | 'check'
  | 'clock'
  | 'arrow'
  | 'route';

const paths: Record<IconName, ReactNode> = {
  overview: (
    <>
      <path d="m3 10 9-7 9 7v10H3z" />
      <path d="M9 20v-7h6v7" />
    </>
  ),
  tracking: (
    <>
      <path d="M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 1 1 16 0Z" />
      <circle cx="12" cy="10" r="2.5" />
    </>
  ),
  deliveries: (
    <>
      <path d="m3 7 9-4 9 4v11l-9 4-9-4zM3 7l9 5 9-5M12 12v10" />
    </>
  ),
  fleet: (
    <>
      <path d="M2 5h13v12H2zM15 9h4l3 4v4h-7" />
      <circle cx="6" cy="18" r="2" />
      <circle cx="18" cy="18" r="2" />
    </>
  ),
  history: (
    <>
      <path d="M3 12a9 9 0 1 0 3-7M3 4v6h6M12 7v5l4 2" />
    </>
  ),
  analytics: (
    <>
      <path d="M3 3v18h18M8 17v-5M13 17V7M18 17V4" />
    </>
  ),
  exit: (
    <>
      <path d="M12 4H4v16h8M11 12h10m-4-4 4 4-4 4" />
    </>
  ),
  pin: (
    <>
      <path d="M19 9c0 5-7 11-7 11S5 14 5 9a7 7 0 1 1 14 0Z" />
      <circle cx="12" cy="9" r="2" />
    </>
  ),
  calendar: (
    <>
      <rect x="3" y="5" width="18" height="16" rx="2" />
      <path d="M7 3v4M17 3v4M3 10h18" />
    </>
  ),
  done: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="m8 12 3 3 5-6" />
    </>
  ),
  globe: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M3 12h18M12 3c3 3 3 15 0 18M12 3c-3 3-3 15 0 18" />
    </>
  ),
  chevron: <path d="m7 10 5 5 5-5" />,
  check: <path d="m5 12 4 4 10-10" />,
  clock: (
    <>
      <circle cx="12" cy="12" r="9" />
      <path d="M12 7v5l4 2" />
    </>
  ),
  arrow: <path d="M5 12h14m-5-5 5 5-5 5" />,
  route: (
    <>
      <circle cx="5" cy="5" r="2" />
      <circle cx="19" cy="19" r="2" />
      <path d="M5 7v5a3 3 0 0 0 3 3h8a3 3 0 0 0 3-3V7a3 3 0 0 0-3-3h-4" />
    </>
  ),
  search: (
    <>
      <circle cx="10" cy="10" r="6" />
      <path d="m15 15 6 6" />
    </>
  ),
};

export function EnterpriseIcon({ name }: { name: IconName }) {
  return (
    <svg
      className="wj-e-icon"
      viewBox="0 0 24 24"
      aria-hidden="true"
      fill="none"
      stroke="currentColor"
      strokeWidth="1.65"
      strokeLinecap="round"
      strokeLinejoin="round"
    >
      {paths[name]}
    </svg>
  );
}
