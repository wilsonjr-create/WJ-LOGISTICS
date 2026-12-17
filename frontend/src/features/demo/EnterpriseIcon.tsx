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
  | 'route'
  | 'expand'
  | 'shrink'
  | 'sun'
  | 'moon'
  | 'collapseNav'
  | 'expandNav'
  | 'drivers'
  | 'trucks'
  | 'cargo'
  | 'driverAnalysis'
  | 'cloud'
  | 'partlyCloudy'
  | 'rain'
  | 'snow'
  | 'fog'
  | 'storm';

const paths: Record<IconName, ReactNode> = {
  drivers: (
    <>
      <circle cx="12" cy="7" r="4" />
      <path d="M4 21v-3a6 6 0 0 1 6-6h4a6 6 0 0 1 6 6v3" />
    </>
  ),
  trucks: (
    <>
      <path d="M2 5h13v12H2zM15 9h4l3 4v4h-7" />
      <circle cx="6" cy="18" r="2" />
      <circle cx="18" cy="18" r="2" />
    </>
  ),
  cargo: (
    <>
      <rect x="3" y="7" width="18" height="14" rx="1" />
      <path d="M3 7l3-4h12l3 4M12 3v4M8 11h8" />
    </>
  ),
  driverAnalysis: (
    <>
      <circle cx="8" cy="6" r="3" />
      <path d="M2 18v-3a5 5 0 0 1 5-5h2M13 21v-6m4 6v-9m4 9V8" />
    </>
  ),
  cloud: <path d="M5 18a4 4 0 1 1 .4-8 7 7 0 0 1 13 1 3.5 3.5 0 0 1 0 7z" />,
  partlyCloudy: (
    <>
      <path d="M12 2v2M3 5l2 2M2 12h2M12 6a5 5 0 0 0-6 5" />
      <path d="M6 20a4 4 0 0 1 0-8 5 5 0 0 1 9-2 5 5 0 0 1 3 10z" />
    </>
  ),
  rain: (
    <>
      <path d="M5 15a4 4 0 1 1 1-8 6 6 0 0 1 11 1 4 4 0 0 1 1 7zM8 18l-2 3m7-3-2 3m7-3-2 3" />
    </>
  ),
  snow: (
    <>
      <path d="M12 2v20M3 7l18 10M3 17 21 7M9 4l3 3 3-3M9 20l3-3 3 3M3 12l4-2-1-4M18 18l-1-4 4-2M3 12l4 2-1 4M18 6l-1 4 4 2" />
    </>
  ),
  fog: (
    <>
      <path d="M5 13a4 4 0 1 1 1-8 6 6 0 0 1 11 1 4 4 0 0 1 1 7zM3 17h18M6 21h12" />
    </>
  ),
  storm: (
    <>
      <path d="M5 15a4 4 0 1 1 1-8 6 6 0 0 1 11 1 4 4 0 0 1 1 7h-4M11 13l-3 5h5l-2 4" />
    </>
  ),
  overview: (
    <>
      <rect x="3" y="3" width="18" height="18" rx="2" />
      <path d="M3 9h18M10 9v12M14 14h3M14 17h3" />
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
  collapseNav: (
    <>
      <rect x="3" y="4" width="18" height="16" rx="2" />
      <path d="M9 4v16m7-11-3 3 3 3" />
    </>
  ),
  expandNav: (
    <>
      <rect x="3" y="4" width="18" height="16" rx="2" />
      <path d="M9 4v16m5-11 3 3-3 3" />
    </>
  ),
  expand: <path d="M9 3H3v6m12-6h6v6M3 15v6h6m12-6v6h-6" />,
  shrink: <path d="M3 9h6V3m6 0v6h6M9 21v-6H3m18 0h-6v6" />,
  sun: (
    <>
      <circle cx="12" cy="12" r="4" />
      <path d="M12 2v2m0 16v2M2 12h2m16 0h2M4.9 4.9l1.4 1.4m11.4 11.4 1.4 1.4M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
    </>
  ),
  moon: <path d="M20.9 14.8A9.2 9.2 0 0 1 9.2 3.1 9 9 0 1 0 20.9 14.8Z" />,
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
