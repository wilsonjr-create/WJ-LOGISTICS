import { render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { DemoEntry } from './DemoEntry';

vi.mock('../features/demo/DemoControlTower', () => ({
  DemoControlTower: () => <main>Demo control tower</main>,
}));

vi.mock('../features/institutional/InstitutionalSite', () => ({
  InstitutionalSite: ({ path, demoEnabled }: { path: string; demoEnabled: boolean }) => (
    <main>
      Institutional site: {path} · {demoEnabled ? 'demo enabled' : 'demo disabled'}
    </main>
  ),
}));

describe('Demo entry route isolation', () => {
  it('loads the control tower for the enabled demo route', async () => {
    render(<DemoEntry path="/demo" demoEnabled />);
    expect(await screen.findByText('Demo control tower')).toBeInTheDocument();
    expect(screen.queryByText(/Institutional site:/)).not.toBeInTheDocument();
  });

  it('retains the HTTPS demo admission gate', async () => {
    render(<DemoEntry path="/demo" demoEnabled={false} />);
    expect(
      await screen.findByText('Institutional site: /demo · demo disabled'),
    ).toBeInTheDocument();
    expect(screen.queryByText('Demo control tower')).not.toBeInTheDocument();
  });

  it('passes the requested institutional route through unchanged', async () => {
    render(<DemoEntry path="/technology" demoEnabled />);
    expect(
      await screen.findByText('Institutional site: /technology · demo enabled'),
    ).toBeInTheDocument();
    expect(screen.queryByText('Demo control tower')).not.toBeInTheDocument();
  });
});
