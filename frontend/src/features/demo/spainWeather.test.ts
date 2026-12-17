import { describe, expect, it } from 'vitest';
import { conditionFor, parseWeather, weatherCities } from './spainWeather';
const now = Date.parse('2026-12-16T12:15:00Z');
const fixture = () =>
  weatherCities.map(() => ({
    current_units: { temperature_2m: '°C' },
    current: { temperature_2m: 10, weather_code: 0, is_day: 1, time: '2026-12-16T12:15' },
  }));
describe('weather provider contract', () => {
  it('maps provider readings to the configured 18 cities', () => {
    const snapshot = parseWeather(fixture(), now);
    expect(snapshot.readings).toHaveLength(18);
    expect(snapshot.readings[0]).toMatchObject({
      city: 'Madrid',
      temperature: 10,
      condition: 'sun',
    });
  });
  it('marks a missing city unavailable without fabricating a temperature', () => {
    const data = fixture();
    data[1]!.current.temperature_2m = NaN;
    expect(parseWeather(data, now).readings[1]).toMatchObject({
      temperature: null,
      condition: 'unknown',
    });
  });
  it('rejects invalid inventory or outdated readings', () => {
    expect(() => parseWeather([], now)).toThrow();
    expect(() => parseWeather(fixture(), now + 2 * 3600_000)).toThrow();
  });
  it('distinguishes day, night, clouds and precipitation', () => {
    expect([
      conditionFor(0, true),
      conditionFor(0, false),
      conditionFor(3, true),
      conditionFor(61, true),
      conditionFor(95, true),
      conditionFor(73, true),
    ]).toEqual(['sun', 'moon', 'cloud', 'rain', 'storm', 'snow']);
  });
});
