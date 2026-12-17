import { lazy, Suspense } from 'react';

const DemoControlTower = lazy(() =>
  import('../features/demo/DemoControlTower').then(({ DemoControlTower }) => ({
    default: DemoControlTower,
  })),
);
const InstitutionalSite = lazy(() =>
  import('../features/institutional/InstitutionalSite').then(({ InstitutionalSite }) => ({
    default: InstitutionalSite,
  })),
);

interface DemoEntryProps {
  path: string;
  demoEnabled: boolean;
}

export function DemoEntry({ path, demoEnabled }: DemoEntryProps) {
  return (
    <Suspense fallback={null}>
      {demoEnabled && path === '/demo' ? (
        <DemoControlTower />
      ) : (
        <InstitutionalSite path={path} demoEnabled={demoEnabled} />
      )}
    </Suspense>
  );
}
