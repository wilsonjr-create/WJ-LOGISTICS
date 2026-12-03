import { useEffect, useState } from 'react';
import { content, navigationPaths } from './content';
import type { ContentPage } from './content';
import { isLanguage, readLanguage, saveLanguage } from './language';
import './institutional.css';

function PillarIcon({ index }: { index: number }) {
  return (
    <svg viewBox="0 0 32 32" fill="none" stroke="currentColor" strokeWidth="1.5" aria-hidden="true">
      {index === 0 && (
        <>
          <path d="M3 7h17v17H3zM20 13h5l4 6v5h-9" />
          <circle cx="9" cy="25" r="3" />
          <circle cx="24" cy="25" r="3" />
        </>
      )}
      {index === 1 && (
        <>
          <path d="M26 13c0 7-10 16-10 16S6 20 6 13a10 10 0 0 1 20 0Z" />
          <circle cx="16" cy="13" r="3" />
        </>
      )}
      {index === 2 && (
        <>
          <path d="M4 28V17M12 28V13M20 28V9M28 28V4" />
          <path d="m4 12 8-7 7 2 9-5" />
        </>
      )}
      {index === 3 && (
        <>
          <path d="m16 3 12 5v8c0 8-12 13-12 13S4 24 4 16V8Z" />
          <path d="m10 16 4 4 8-9" />
        </>
      )}
    </svg>
  );
}

interface InstitutionalSiteProps {
  path: string;
}

export function InstitutionalSite({ path }: InstitutionalSiteProps) {
  const [language, setLanguage] = useState(readLanguage);
  const [menuOpen, setMenuOpen] = useState(false);
  const copy = content[language];

  const pageKey = path.slice(1);
  const isHome = path === '/';

  const page = Object.prototype.hasOwnProperty.call(copy.pages, pageKey)
    ? copy.pages[pageKey as ContentPage]
    : undefined;

  const heading = isHome ? copy.headline : (page?.title ?? '404');

  useEffect(() => {
    document.documentElement.lang = language;
    document.title = `WJ Logistics | ${heading}`;
  }, [language, heading]);

  return (
    <div className="wj-site">
      <a className="wj-skip" href="#site-content">
        {copy.skip}
      </a>

      <header className="wj-site-header">
        <div className="wj-site-header-inner">
          <a href="/" className="wj-site-brand" aria-label="WJ Logistics">
            <img src="/brand/wj-mark.svg" alt="" width="70" height="43" />
            <span>
              <strong>WJ LOGISTICS</strong>
              <small>INTELLIGENT TRANSPORT SOLUTIONS</small>
            </span>
          </a>

          <button
            type="button"
            className="wj-menu-toggle"
            aria-label="Menu"
            aria-expanded={menuOpen}
            aria-controls="institutional-navigation"
            onClick={() => setMenuOpen((previous) => !previous)}
          >
            <span aria-hidden="true">{menuOpen ? '×' : '☰'}</span>
          </button>

          <div
            id="institutional-navigation"
            className={`wj-site-navigation${menuOpen ? ' is-open' : ''}`}
          >
            <nav aria-label="WJ Logistics">
              {navigationPaths.map((href, index) => (
                <a key={href} href={href} aria-current={path === href ? 'page' : undefined}>
                  {copy.navigation[index]}
                </a>
              ))}
            </nav>

            <div className="wj-site-actions">
              <label className="wj-language">
                <svg
                  viewBox="0 0 24 24"
                  fill="none"
                  stroke="currentColor"
                  strokeWidth="1.5"
                  aria-hidden="true"
                >
                  <circle cx="12" cy="12" r="9" />
                  <ellipse cx="12" cy="12" rx="4" ry="9" />
                  <path d="M3 12h18" />
                </svg>
                <select
                  aria-label={copy.language}
                  value={language}
                  onChange={(event) => {
                    const value = event.target.value;

                    if (isLanguage(value)) {
                      saveLanguage(value);
                      setLanguage(value);
                    }
                  }}
                >
                  <option value="en">EN</option>
                  <option value="pt">PT</option>
                  <option value="es">ES</option>
                </select>
              </label>

              <a className="wj-site-button wj-site-outline" href="/login">
                {copy.secure}
              </a>
              <a className="wj-site-button wj-site-primary" href="/demo">
                {copy.demo}
              </a>
            </div>
          </div>
        </div>
      </header>

      <main id="site-content" tabIndex={-1}>
        {isHome ? (
          <>
            <section className="wj-site-hero" aria-labelledby="hero-heading">
              <img
                className="wj-hero-image"
                src="/brand/wj-hero.webp"
                alt=""
                width="1774"
                height="887"
                fetchPriority="high"
              />
              <div className="wj-hero-shade" />
              <div className="wj-site-container wj-hero-content">
                <div className="wj-hero-copy">
                  <p className="wj-site-eyebrow">{copy.eyebrow}</p>
                  <h1 id="hero-heading">{copy.headline}</h1>
                  <p className="wj-hero-description">{copy.description}</p>
                  <div className="wj-hero-actions">
                    <a className="wj-site-button wj-site-primary" href="/demo">
                      <span aria-hidden="true">▶</span> {copy.demo}
                    </a>
                    <a className="wj-site-button wj-site-outline" href="/login">
                      {copy.secure}
                    </a>
                  </div>
                  <p className="wj-demo-note">{copy.demoNote}</p>
                </div>
              </div>
            </section>

            <section className="wj-pillar-section">
              <div className="wj-site-container wj-pillars">
                {copy.pillars.map((pillar, index) => (
                  <div className="wj-pillar" key={index}>
                    <PillarIcon index={index} />
                    <div>
                      <h2>{pillar.title}</h2>
                      <p>{pillar.description}</p>
                    </div>
                  </div>
                ))}
              </div>
              <div className="wj-site-container wj-platform-link">
                <a href="/platform">
                  {copy.platformLink} <span aria-hidden="true">→</span>
                </a>
              </div>
            </section>
          </>
        ) : (
          <section className="wj-site-container wj-inner-page">
            <div className="wj-inner-heading">
              <p className="wj-site-eyebrow">{page?.eyebrow ?? 'WJ LOGISTICS'}</p>
              <h1>{heading}</h1>
              {page && <p>{page.description}</p>}
            </div>

            {page ? (
              <div className="wj-topic-grid">
                {page.topics.map((topic, index) => (
                  <article key={index} className="wj-topic">
                    <span aria-hidden="true" className="wj-topic-number">
                      {String(index + 1).padStart(2, '0')}
                    </span>
                    <h2>{topic.title}</h2>
                    <p>{topic.description}</p>
                  </article>
                ))}
              </div>
            ) : (
              <a className="wj-site-button wj-site-outline" href="/">
                {copy.navigation[0]}
              </a>
            )}
          </section>
        )}
      </main>

      <footer className="wj-site-footer">
        <div className="wj-site-container wj-footer-inner">
          <div>
            <strong>WJ LOGISTICS</strong>
            <p>{copy.footer}</p>
          </div>
          <a href="https://github.com/wilsonjr-create/WJ-LOGISTICS">{copy.repository} ↗</a>
        </div>
      </footer>
    </div>
  );
}
