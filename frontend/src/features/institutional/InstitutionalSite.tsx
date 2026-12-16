import { useEffect, useState } from 'react';
import { DemoSessionPanel } from '../demo/DemoSessionPanel';
import { content, editorial, navigationPaths } from './content';
import type { ContentPage, Language } from './content';
import { readLanguage, saveLanguage } from './language';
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

const sections = ['platform', 'solutions', 'technology', 'about'] as const;

const languages = [
  ['pt', 'PT', 'Português'],
  ['en', 'EN', 'English'],
  ['es', 'ES', 'Español'],
] as const;

type Section = (typeof sections)[number];

function isSection(value: string): value is Section {
  return sections.some((section) => section === value);
}

function EditorialSection({
  section,
  language,
  standalone = false,
}: {
  section: Section;
  language: Language;
  standalone?: boolean;
}) {
  const page = content[language].pages[section];
  const Heading = standalone ? 'h1' : 'h2';

  return (
    <section
      id={section}
      className={`wj-editorial wj-editorial-${section}`}
      aria-labelledby={`${section}-heading`}
    >
      <div className="wj-editorial-visual">
        <img
          src={`/brand/wj-${section}.webp`}
          alt=""
          width="1672"
          height="941"
          loading="lazy"
          decoding="async"
        />
        <div className="wj-editorial-shade" />
        <div className="wj-site-container wj-editorial-intro">
          <div className="wj-editorial-heading wj-premium-reveal">
            <p className="wj-site-eyebrow">{page.eyebrow}</p>
            <Heading id={`${section}-heading`}>{page.title}</Heading>
            <p>{page.description}</p>
          </div>
        </div>
      </div>
      <div className="wj-site-container wj-editorial-body">
        <p className="wj-editorial-lead wj-premium-reveal">{editorial[language][section]}</p>
        <div className="wj-editorial-topics">
          {page.topics.map((topic) => (
            <article key={topic.title} className="wj-editorial-topic wj-premium-reveal min-w-0">
              <h3>{topic.title}</h3>
              <p>{topic.description}</p>
            </article>
          ))}
        </div>
      </div>
    </section>
  );
}

interface InstitutionalSiteProps {
  path: string;
  demoEnabled?: boolean;
}

export function InstitutionalSite({ path, demoEnabled = false }: InstitutionalSiteProps) {
  const [language, setLanguage] = useState(readLanguage);
  const [menuOpen, setMenuOpen] = useState(false);
  const [activePath, setActivePath] = useState(path);
  const copy = content[language];

  const pageKey = path.slice(1);
  const showSession = demoEnabled && pageKey === 'demo';
  const isHome = path === '/';

  const page = Object.prototype.hasOwnProperty.call(copy.pages, pageKey)
    ? copy.pages[pageKey as ContentPage]
    : undefined;

  const heading = isHome ? copy.headline : (page?.title ?? '404');

  useEffect(() => {
    document.documentElement.lang = language;
    document.title = `WJ Logistics | ${heading}`;
  }, [language, heading]);

  useEffect(() => {
    if (!isHome) {
      return;
    }

    let frame = 0;

    const updateActiveSection = () => {
      const threshold = window.innerHeight * 0.38;
      let current = '/';

      for (const section of sections) {
        const element = document.getElementById(section);

        if (element && element.getBoundingClientRect().top <= threshold) {
          current = `/${section}`;
        }
      }

      setActivePath(current);
    };

    const onScroll = () => {
      window.cancelAnimationFrame(frame);
      frame = window.requestAnimationFrame(updateActiveSection);
    };

    const initialSection = window.location.hash.slice(1);

    if (isSection(initialSection)) {
      document.getElementById(initialSection)?.scrollIntoView?.({
        behavior: 'instant',
      });
    }

    onScroll();

    window.addEventListener('scroll', onScroll, { passive: true });
    window.addEventListener('resize', onScroll);

    return () => {
      window.cancelAnimationFrame(frame);
      window.removeEventListener('scroll', onScroll);
      window.removeEventListener('resize', onScroll);
    };
  }, [isHome]);

  const currentPath = isHome ? activePath : path;

  return (
    <div className="wj-site wj-immersive">
      <a className="wj-skip" href="#site-content">
        {copy.skip}
      </a>

      <header className="wj-site-header backdrop-blur-xl">
        <div className="wj-site-header-inner">
          <a
            href="/#home"
            className="wj-site-brand"
            aria-label="WJ Logistics"
            onClick={() => setMenuOpen(false)}
          >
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
                <a
                  key={href}
                  href={href === '/' ? '/#home' : `/#${href.slice(1)}`}
                  aria-current={currentPath === href ? (isHome ? 'location' : 'page') : undefined}
                  onClick={() => setMenuOpen(false)}
                >
                  {copy.navigation[index]}
                </a>
              ))}
            </nav>

            <div className="wj-site-actions">
              <div
                className="wj-language-premium select-none"
                role="group"
                aria-label={copy.language}
              >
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
                {languages.map(([value, label, name]) => (
                  <button
                    key={value}
                    type="button"
                    title={name}
                    lang={value}
                    aria-pressed={language === value}
                    onClick={() => {
                      saveLanguage(value);
                      setLanguage(value);
                    }}
                  >
                    {label}
                  </button>
                ))}
              </div>

              {!demoEnabled && (
                <a
                  className="wj-site-button wj-site-outline select-none motion-safe:hover:-translate-y-0.5 motion-safe:active:translate-y-0 motion-safe:active:scale-[0.99]"
                  href="/login"
                >
                  {copy.secure}
                </a>
              )}
              {!showSession && (
                <a
                  className="wj-site-button wj-site-primary select-none motion-safe:hover:-translate-y-0.5 motion-safe:active:translate-y-0 motion-safe:active:scale-[0.99]"
                  href="/demo"
                >
                  {copy.demo}
                </a>
              )}
            </div>
          </div>
        </div>
      </header>

      <main id="site-content" tabIndex={-1}>
        {isHome ? (
          <>
            <section id="home" className="wj-site-hero" aria-labelledby="hero-heading">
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
                <div className="wj-hero-copy wj-premium-intro">
                  <p className="wj-site-eyebrow">{copy.eyebrow}</p>
                  <h1 id="hero-heading">{copy.headline}</h1>
                  <p className="wj-hero-description">{copy.description}</p>
                  <div className="wj-hero-actions">
                    <a
                      className="wj-site-button wj-site-primary select-none motion-safe:hover:-translate-y-0.5 motion-safe:active:translate-y-0 motion-safe:active:scale-[0.99]"
                      href="/demo"
                    >
                      <span aria-hidden="true">▶</span> {copy.demo}
                    </a>
                    {!demoEnabled && (
                      <a
                        className="wj-site-button wj-site-outline select-none motion-safe:hover:-translate-y-0.5 motion-safe:active:translate-y-0 motion-safe:active:scale-[0.99]"
                        href="/login"
                      >
                        {copy.secure}
                      </a>
                    )}
                  </div>
                  {!demoEnabled && <p className="wj-demo-note">{copy.demoNote}</p>}
                </div>
              </div>
            </section>

            <section className="wj-pillar-section">
              <div className="wj-site-container wj-pillars">
                {copy.pillars.map((pillar, index) => (
                  <div className="wj-pillar" key={pillar.title}>
                    <PillarIcon index={index} />
                    <div>
                      <h2>{pillar.title}</h2>
                      <p>{pillar.description}</p>
                    </div>
                  </div>
                ))}
              </div>

              <div className="wj-site-container wj-platform-link">
                <a href="/#platform">
                  {copy.platformLink} <span aria-hidden="true">↓</span>
                </a>
              </div>
            </section>

            {sections.map((section) => (
              <EditorialSection key={section} section={section} language={language} />
            ))}
          </>
        ) : showSession ? (
          <section className="wj-site-container pt-5 pb-12 sm:pt-7">
            <h1 className="mb-4 text-2xl font-semibold sm:text-3xl">{heading}</h1>
            <DemoSessionPanel language={language} />
          </section>
        ) : isSection(pageKey) ? (
          <EditorialSection section={pageKey} language={language} standalone />
        ) : (
          <section className="wj-site-container wj-inner-page">
            <div className="wj-inner-heading">
              <p className="wj-site-eyebrow">{page?.eyebrow ?? 'WJ LOGISTICS'}</p>
              <h1>{heading}</h1>
              {page && <p>{page.description}</p>}
            </div>

            {page ? (
              <div className="wj-editorial-topics">
                {page.topics.map((topic) => (
                  <article
                    key={topic.title}
                    className="wj-editorial-topic wj-premium-reveal min-w-0"
                  >
                    <h2>{topic.title}</h2>
                    <p>{topic.description}</p>
                  </article>
                ))}
              </div>
            ) : (
              <a
                className="wj-site-button wj-site-outline select-none motion-safe:hover:-translate-y-0.5 motion-safe:active:translate-y-0 motion-safe:active:scale-[0.99]"
                href="/"
              >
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
