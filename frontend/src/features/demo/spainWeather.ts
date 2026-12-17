export const weatherCities = [
  ['Madrid', 40.4168, -3.7038],
  ['Barcelona', 41.3874, 2.1686],
  ['Valencia', 39.4699, -0.3763],
  ['Sevilla', 37.3891, -5.9845],
  ['Zaragoza', 41.6488, -0.8891],
  ['Málaga', 36.7213, -4.4214],
  ['Murcia', 37.9922, -1.1307],
  ['Palma', 39.5696, 2.6502],
  ['Bilbao', 43.263, -2.935],
  ['Alicante', 38.3452, -0.481],
  ['Córdoba', 37.8882, -4.7794],
  ['Granada', 37.1773, -3.5986],
  ['Valladolid', 41.6523, -4.7245],
  ['Vigo', 42.2406, -8.7207],
  ['Pamplona', 42.8125, -1.6458],
  ['Burgos', 42.3439, -3.6969],
  ['Las Palmas', 28.1235, -15.4363],
  ['Santa Cruz de Tenerife', 28.4636, -16.2518],
] as const;
export type WeatherCondition =
  'sun' | 'moon' | 'partly' | 'cloud' | 'fog' | 'rain' | 'snow' | 'storm' | 'unknown';
export interface CityWeather {
  city: string;
  temperature: number | null;
  condition: WeatherCondition;
  time: string | null;
}
export interface WeatherSnapshot {
  readings: CityWeather[];
  fetchedAt: number;
}
export const WEATHER_REFRESH_MS = 15 * 60 * 1000;
export const weatherSource = 'https://open-meteo.com/';
export function conditionFor(code: number, day: boolean): WeatherCondition {
  if (code === 0) return day ? 'sun' : 'moon';
  if (code === 1 || code === 2) return day ? 'partly' : 'cloud';
  if (code === 3) return 'cloud';
  if ([45, 48].includes(code)) return 'fog';
  if ([51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82].includes(code)) return 'rain';
  if ([71, 73, 75, 77, 85, 86].includes(code)) return 'snow';
  if ([95, 96, 99].includes(code)) return 'storm';
  return 'unknown';
}
export function parseWeather(payload: unknown, now: number): WeatherSnapshot {
  if (!Array.isArray(payload) || payload.length !== weatherCities.length)
    throw new Error('Unexpected weather inventory');
  const readings = weatherCities.map(([city], index): CityWeather => {
    const entry = payload[index] as
      | {
          current?: {
            temperature_2m?: unknown;
            weather_code?: unknown;
            is_day?: unknown;
            time?: unknown;
          };
          current_units?: { temperature_2m?: unknown };
        }
      | undefined;
    const current = entry?.current;
    if (
      !current ||
      entry?.current_units?.temperature_2m !== '°C' ||
      typeof current.temperature_2m !== 'number' ||
      !Number.isFinite(current.temperature_2m) ||
      typeof current.weather_code !== 'number' ||
      !Number.isInteger(current.weather_code) ||
      (current.is_day !== 0 && current.is_day !== 1) ||
      typeof current.time !== 'string' ||
      !/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}(?::\d{2})?$/.test(current.time)
    ) {
      return { city, temperature: null, condition: 'unknown', time: null };
    }
    const time = current.time + 'Z';
    const at = Date.parse(time);
    if (!Number.isFinite(at) || Math.abs(now - at) > 90 * 60_000)
      return { city, temperature: null, condition: 'unknown', time: null };
    return {
      city,
      temperature: current.temperature_2m,
      condition: conditionFor(current.weather_code, current.is_day === 1),
      time,
    };
  });
  if (!readings.some((reading) => reading.temperature !== null))
    throw new Error('No valid current readings');
  return { readings, fetchedAt: now };
}

let cached: WeatherSnapshot | undefined;
let pending: Promise<WeatherSnapshot> | undefined;
export function requestSpainWeather(): Promise<WeatherSnapshot> {
  if (cached && Date.now() - cached.fetchedAt < WEATHER_REFRESH_MS - 30_000)
    return Promise.resolve(cached);
  if (pending) return pending;
  const params = new URLSearchParams({
    latitude: weatherCities.map((city) => city[1]).join(','),
    longitude: weatherCities.map((city) => city[2]).join(','),
    current: 'temperature_2m,weather_code,is_day',
    temperature_unit: 'celsius',
    timezone: 'UTC',
  });
  pending = fetch('https://api.open-meteo.com/v1/forecast?' + params.toString(), {
    credentials: 'omit',
    referrerPolicy: 'no-referrer',
    mode: 'cors',
    signal: AbortSignal.timeout(12_000),
  })
    .then(async (response) => {
      if (!response.ok) throw new Error('Weather provider unavailable');
      const value = parseWeather(await response.json(), Date.now());
      cached = value;
      return value;
    })
    .finally(() => {
      pending = undefined;
    });
  return pending;
}
