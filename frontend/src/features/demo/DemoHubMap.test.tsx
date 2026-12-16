import { render, screen } from '@testing-library/react';
import { describe, expect, it } from 'vitest';
import { ControlTowerContext } from './controlTowerContext';
import { DemoHubMap } from './DemoHubMap';
import type { DemoDelivery } from './demoWorkspace';

const deliveries: DemoDelivery[] = [
  {
    id: '12345678-0000-4000-8000-000000000001',
    reference: 'WJ-01',
    origin: 'Madrid',
    destination: 'Valencia',
    status: 'IN_TRANSIT',
  },
];

describe('Madrid hub map', () => {
  it('renders the actual workspace destination and status', () => {
    render(
      <ControlTowerContext.Provider value={true}>
        <DemoHubMap deliveries={deliveries} language="en" fallback={null} />
      </ControlTowerContext.Provider>,
    );
    const map = screen.getByRole('img', { name: 'Madrid delivery network' });
    expect(map.textContent).toContain('Valencia');
    expect(map.querySelector('[data-delivery-status="IN_TRANSIT"]')).not.toBeNull();
  });

  it('retains the existing map outside the dedicated dashboard', () => {
    render(<DemoHubMap deliveries={deliveries} language="en" fallback={<p>Existing map</p>} />);
    expect(screen.getByText('Existing map')).toBeVisible();
  });
});
