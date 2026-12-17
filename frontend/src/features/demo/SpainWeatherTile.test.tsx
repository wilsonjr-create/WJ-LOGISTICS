import { fireEvent, render, screen } from '@testing-library/react';
import { describe, expect, it, vi } from 'vitest';
import { SpainWeatherTile } from './SpainWeatherTile';
import { weatherCities } from './spainWeather';
vi.mock('./spainWeather', async (importOriginal) => {
  const original = await importOriginal<typeof import('./spainWeather')>();
  return {
    ...original,
    requestSpainWeather: vi.fn(async () => ({
      fetchedAt: Date.now(),
      readings: original.weatherCities.map(([city], i) => ({
        city,
        temperature: i === 0 ? null : 12,
        condition: i === 0 ? 'unknown' : 'cloud',
        time: null,
      })),
    })),
  };
});
describe('weather tile', () => {
  it('renders missing temperatures, rotates city pairs and expands the complete inventory', async () => {
    const { container } = render(<SpainWeatherTile language="en" />);
    await screen.findByText('Madrid');
    expect(container.querySelector('[data-weather-state]')).toHaveAttribute(
      'data-weather-state',
      'partial',
    );
    expect(screen.getByText('—')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Next cities' }));
    expect(screen.getByText('Valencia')).toBeInTheDocument();
    fireEvent.click(screen.getByRole('button', { name: 'Weather · Spain' }));
    expect(container.querySelectorAll('.wj-weather-list .wj-weather-reading')).toHaveLength(
      weatherCities.length,
    );
    expect(screen.getByRole('link', { name: /Open-Meteo/ })).toBeInTheDocument();
  });
});
