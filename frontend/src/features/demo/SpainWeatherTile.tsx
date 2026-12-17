import { useEffect, useState } from 'react';
import type { Language } from '../institutional/content';
import type { CityWeather, WeatherCondition, WeatherSnapshot } from './spainWeather';
import { requestSpainWeather, weatherSource, WEATHER_REFRESH_MS } from './spainWeather';
import { enterpriseLocale, madridTimeZone } from './enterpriseLocale';
import { EnterpriseIcon } from './EnterpriseIcon';

const copy = {
  en: {
    title: 'Weather · Spain',
    loading: 'Updating weather…',
    unavailable: 'Weather unavailable',
    previous: 'Previous cities',
    next: 'Next cities',
    updated: 'Updated',
    live: 'Current conditions',
    stale: 'Last successful update',
    sun: 'Clear',
    moon: 'Clear night',
    partly: 'Partly cloudy',
    cloud: 'Cloudy',
    fog: 'Fog',
    rain: 'Rain',
    snow: 'Snow',
    storm: 'Thunderstorm',
    unknown: 'Unknown',
    close: 'Close weather',
    attribution: 'Open-Meteo · CC BY 4.0',
  },
  pt: {
    title: 'Clima · Espanha',
    loading: 'Consultando clima…',
    unavailable: 'Clima indisponível',
    previous: 'Cidades anteriores',
    next: 'Próximas cidades',
    updated: 'Atualizado',
    live: 'Condições atuais',
    stale: 'Última atualização disponível',
    sun: 'Céu limpo',
    moon: 'Noite limpa',
    partly: 'Parcialmente nublado',
    cloud: 'Nublado',
    fog: 'Neblina',
    rain: 'Chuva',
    snow: 'Neve',
    storm: 'Tempestade',
    unknown: 'Desconhecido',
    close: 'Fechar clima',
    attribution: 'Open-Meteo · CC BY 4.0',
  },
  es: {
    title: 'Tiempo · España',
    loading: 'Consultando el tiempo…',
    unavailable: 'Tiempo no disponible',
    previous: 'Ciudades anteriores',
    next: 'Siguientes ciudades',
    updated: 'Actualizado',
    live: 'Condiciones actuales',
    stale: 'Última actualización disponible',
    sun: 'Despejado',
    moon: 'Noche despejada',
    partly: 'Parcialmente nublado',
    cloud: 'Nublado',
    fog: 'Niebla',
    rain: 'Lluvia',
    snow: 'Nieve',
    storm: 'Tormenta',
    unknown: 'Desconocido',
    close: 'Cerrar tiempo',
    attribution: 'Open-Meteo · CC BY 4.0',
  },
} as const;
const iconFor: Record<WeatherCondition, Parameters<typeof EnterpriseIcon>[0]['name']> = {
  sun: 'sun',
  moon: 'moon',
  partly: 'partlyCloudy',
  cloud: 'cloud',
  fog: 'fog',
  rain: 'rain',
  snow: 'snow',
  storm: 'storm',
  unknown: 'cloud',
};
function Reading({
  reading,
  language,
  full = false,
}: {
  reading: CityWeather;
  language: Language;
  full?: boolean;
}) {
  const text = copy[language];
  return (
    <span
      className="wj-weather-reading"
      data-condition={reading.condition}
      title={reading.temperature === null ? text.unavailable : text[reading.condition]}
    >
      <EnterpriseIcon name={iconFor[reading.condition]} />
      <span>
        <strong>{reading.city}</strong>
        {full && (
          <small>{reading.temperature === null ? text.unavailable : text[reading.condition]}</small>
        )}
      </span>
      <b>{reading.temperature === null ? '—' : Math.round(reading.temperature) + '°C'}</b>
    </span>
  );
}
export function SpainWeatherTile({ language }: { language: Language }) {
  const text = copy[language];
  const [snapshot, setSnapshot] = useState<WeatherSnapshot>();
  const [error, setError] = useState(false);
  const [index, setIndex] = useState(0);
  const [open, setOpen] = useState(false);
  const [focused, setFocused] = useState(false);
  useEffect(() => {
    let active = true;
    async function refresh() {
      try {
        const data = await requestSpainWeather();
        if (active) {
          setSnapshot(data);
          setError(false);
        }
      } catch {
        if (active) setError(true);
      }
    }
    void refresh();
    const timer = window.setInterval(() => void refresh(), WEATHER_REFRESH_MS);
    return () => {
      active = false;
      window.clearInterval(timer);
    };
  }, []);
  const count = snapshot?.readings.length ?? 0;
  useEffect(() => {
    if (
      open ||
      focused ||
      count < 2 ||
      window.matchMedia?.('(prefers-reduced-motion: reduce)').matches
    )
      return;
    const timer = window.setInterval(() => setIndex((previous) => (previous + 2) % count), 7000);
    return () => window.clearInterval(timer);
  }, [count, open, focused]);
  const items = snapshot?.readings ?? [];
  const state = error
    ? snapshot
      ? 'stale'
      : 'error'
    : !snapshot
      ? 'loading'
      : items.every((item) => item.temperature !== null)
        ? 'live'
        : 'partial';
  return (
    <section
      className="wj-weather-tile wj-e-panel"
      data-weather-state={state}
      onMouseEnter={() => setFocused(true)}
      onMouseLeave={() => setFocused(false)}
      onKeyDown={(event) => {
        if (event.key === 'Escape') setOpen(false);
      }}
    >
      <div className="wj-weather-top">
        <button
          className="wj-weather-open"
          type="button"
          aria-expanded={open}
          onClick={() => setOpen((value) => !value)}
        >
          {text.title}
          <EnterpriseIcon name="chevron" />
        </button>
        {count > 2 && (
          <button
            className="wj-weather-next"
            type="button"
            aria-label={text.next}
            onClick={() => setIndex((previous) => (previous + 2) % count)}
          >
            <EnterpriseIcon name="arrow" />
          </button>
        )}
      </div>
      {!snapshot ? (
        <span className="wj-weather-message" role="status">
          {error ? text.unavailable : text.loading}
        </span>
      ) : (
        <div className="wj-weather-preview" aria-live="off">
          <Reading reading={items[index % count]!} language={language} />
          <Reading reading={items[(index + 1) % count]!} language={language} />
        </div>
      )}
      {state === 'stale' && <small className="wj-weather-message">{text.stale}</small>}
      {open && (
        <div className="wj-weather-popover">
          <header>
            <strong>{text.title}</strong>
            <button type="button" onClick={() => setOpen(false)} aria-label={text.close}>
              ×
            </button>
          </header>
          <p className="wj-weather-message">
            {state === 'error'
              ? text.unavailable
              : state === 'loading'
                ? text.loading
                : state === 'stale'
                  ? text.stale
                  : text.live}
          </p>
          <div className="wj-weather-list">
            {items.map((item) => (
              <Reading key={item.city} reading={item} language={language} full />
            ))}
          </div>
          <footer>
            {snapshot && (
              <span>
                {text.updated}{' '}
                {new Intl.DateTimeFormat(enterpriseLocale(language), {
                  timeZone: madridTimeZone,
                  hour: '2-digit',
                  minute: '2-digit',
                }).format(snapshot.fetchedAt)}{' '}
                · Madrid
              </span>
            )}
            <a href={weatherSource} target="_blank" rel="noreferrer">
              {text.attribution}
            </a>
          </footer>
        </div>
      )}
    </section>
  );
}
