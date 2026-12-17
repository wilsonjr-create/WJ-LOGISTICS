import { createContext } from 'react';

export const enterprisePages = [
  'overview',
  'tracking',
  'deliveries',
  'fleet',
  'drivers',
  'trucks',
  'cargo',
  'driverAnalysis',
  'history',
  'analytics',
] as const;
export type EnterprisePage = (typeof enterprisePages)[number];

export interface EnterpriseNavigation {
  page: EnterprisePage;
  navigate: (page: EnterprisePage) => void;
}

export const EnterpriseNavigationContext = createContext<EnterpriseNavigation | null>(null);
