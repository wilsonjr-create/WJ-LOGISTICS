import { useEffect, useState } from 'react';
import { readLanguage, saveLanguage } from '../institutional/language';
import { DemoSessionPanel } from './DemoSessionPanel';
import { ControlTowerContext } from './controlTowerContext';
import { EnterpriseNavigationContext, enterprisePages } from './enterpriseNavigation';
import type { EnterprisePage } from './enterpriseNavigation';
import { EnterpriseIcon } from './EnterpriseIcon';
import { enterpriseCopy } from './enterpriseCopy';
import { EnterpriseLanguageSelector } from './EnterpriseLanguageSelector';
import { enterpriseLocale, madridTimeZone } from './enterpriseLocale';
import './enterprise-dashboard.css';
import { readEnterpriseTheme, saveEnterpriseTheme } from './enterpriseTheme';
import './enterprise-command-center.css';
import './enterprise-appearance.css';
import './enterprise-operations.css';
import './enterprise-command-v6.css';
import './enterprise-command-v7.css';
import './enterprise-command-v8.css';
import './enterprise-design-lab.css';

function pageFromHash(): EnterprisePage {
  const hash = window.location.hash.slice(1);
  return enterprisePages.find((page) => page === hash) ?? 'overview';
}

export function DemoControlTower() {
  const [language, setLanguage] = useState(readLanguage);
  const [theme, setTheme] = useState(readEnterpriseTheme);
  const [compactNav, setCompactNav] = useState(false);
  const [page, setPage] = useState<EnterprisePage>(pageFromHash);
  const [now, setNow] = useState(() => new Date());
  const text = enterpriseCopy[language];

  function toggleTheme() {
    const next = theme === 'light' ? 'dark' : 'light';
    setTheme(next);
    saveEnterpriseTheme(next);
  }

  function navigate(next: EnterprisePage) {
    setPage(next);
    if (window.location.hash !== '#' + next) window.location.hash = next;
    window.scrollTo({ top: 0, behavior: 'instant' });
  }

  useEffect(() => {
    const handleHash = () => {
      setPage(pageFromHash());
      window.scrollTo(0, 0);
    };
    window.addEventListener('hashchange', handleHash);
    const timer = window.setInterval(() => setNow(new Date()), 30_000);
    return () => {
      window.removeEventListener('hashchange', handleHash);
      window.clearInterval(timer);
    };
  }, []);

  useEffect(() => {
    document.documentElement.lang = enterpriseLocale(language);
    document.title = 'WJ Logistics | ' + text.pages[page];
  }, [language, page, text]);

  return (
    <ControlTowerContext.Provider value={true}>
      <EnterpriseNavigationContext.Provider value={{ page, navigate }}>
        <div
          className="wj-enterprise"
          data-page={page}
          data-theme={theme}
          data-nav={compactNav ? 'compact' : 'full'}
        >
          <aside className="wj-ct-sidebar wj-e-sidebar">
            <div className="wj-e-brand-row">
              <a href="/" className="wj-ct-brand" aria-label="WJ Logistics">
                <span className="wj-e-brandmark">
                  <img src="/brand/wj-mark.svg" width="48" height="32" alt="" />
                </span>
                <strong>WJ LOGISTICS</strong>
              </a>
              <button
                className="wj-e-nav-toggle"
                type="button"
                aria-label={compactNav ? text.expandNavigation : text.collapseNavigation}
                title={compactNav ? text.expandNavigation : text.collapseNavigation}
                aria-expanded={!compactNav}
                onClick={() => setCompactNav((previous) => !previous)}
              >
                <EnterpriseIcon name={compactNav ? 'expandNav' : 'collapseNav'} />
              </button>
            </div>
            <div className="wj-e-sidebar-foot" title={text.hub}>
              <span className="wj-e-hub-mark">
                <EnterpriseIcon name="pin" />
              </span>
              <span>
                <strong>Madrid, ES</strong>
                <small>{text.hub}</small>
              </span>
            </div>
            <nav className="wj-e-nav" aria-label={text.navigation}>
              {[
                { label: text.navOperations, pages: enterprisePages.slice(0, 4) },
                { label: text.navRegistry, pages: enterprisePages.slice(4, 7) },
                { label: text.navReports, pages: enterprisePages.slice(7) },
              ].map((group) => (
                <div key={group.label} className="wj-e-nav-group">
                  <h2>{group.label}</h2>
                  {group.pages.map((item) => (
                    <button
                      type="button"
                      key={item}
                      aria-current={page === item ? 'page' : undefined}
                      aria-label={item === 'overview' ? text.navOverview : text.pages[item]}
                      title={item === 'overview' ? text.navOverview : text.pages[item]}
                      onClick={() => navigate(item)}
                    >
                      <EnterpriseIcon name={item} />
                      <span>{item === 'overview' ? text.navOverview : text.pages[item]}</span>
                    </button>
                  ))}
                </div>
              ))}
            </nav>
            <div className="wj-e-nav-bottom">
              <a className="wj-e-return" href="/" title={text.return} aria-label={text.return}>
                <EnterpriseIcon name="exit" />
                <span>{text.return}</span>
              </a>
            </div>
          </aside>
          <main className="wj-ct-main">
            <header className="wj-e-header">
              <h1>{text.pages[page]}</h1>
              <div className="wj-e-hub">
                <EnterpriseIcon name="pin" />
                {text.hub}
              </div>
              <time className="wj-e-date" dateTime={now.toISOString()}>
                <EnterpriseIcon name="calendar" />
                {new Intl.DateTimeFormat(enterpriseLocale(language), {
                  timeZone: madridTimeZone,
                  dateStyle: 'medium',
                }).format(now)}
              </time>
              <span className="wj-e-simulation">
                <span className="wj-e-dot" />
                {text.simulation}
              </span>
              <time className="wj-e-clock" dateTime={now.toISOString()} title={text.madridTime}>
                <EnterpriseIcon name="clock" />
                {new Intl.DateTimeFormat(enterpriseLocale(language), {
                  timeZone: madridTimeZone,
                  hour: '2-digit',
                  minute: '2-digit',
                  hour12: false,
                }).format(now)}{' '}
                <span>Madrid</span>
              </time>
              <EnterpriseLanguageSelector
                language={language}
                label={text.language}
                onChange={(next) => {
                  saveLanguage(next);
                  setLanguage(next);
                }}
              />
              <button
                type="button"
                className="wj-e-theme-toggle"
                aria-label={theme === 'light' ? text.darkTheme : text.lightTheme}
                title={theme === 'light' ? text.darkTheme : text.lightTheme}
                onClick={toggleTheme}
              >
                <EnterpriseIcon name={theme === 'light' ? 'moon' : 'sun'} />
              </button>
            </header>
            <div className="wj-e-content">
              <div className="wj-e-welcome">
                <h2>{text.intro}</h2>
                <p>{text.introDetail}</p>
              </div>
              <DemoSessionPanel language={language} />
            </div>
          </main>
        </div>
      </EnterpriseNavigationContext.Provider>
    </ControlTowerContext.Provider>
  );
}
