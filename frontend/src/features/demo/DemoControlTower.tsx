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

function pageFromHash(): EnterprisePage {
  const hash = window.location.hash.slice(1);
  return enterprisePages.find((page) => page === hash) ?? 'overview';
}

export function DemoControlTower() {
  const [language, setLanguage] = useState(readLanguage);
  const [page, setPage] = useState<EnterprisePage>(pageFromHash);
  const [now, setNow] = useState(() => new Date());
  const text = enterpriseCopy[language];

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
        <div className="wj-enterprise" data-page={page}>
          <aside className="wj-ct-sidebar wj-e-sidebar">
            <a href="/" className="wj-ct-brand" aria-label="WJ Logistics">
              <img src="/brand/wj-mark.svg" width="48" height="32" alt="" />
              <strong>WJ LOGISTICS</strong>
            </a>
            <nav className="wj-e-nav" aria-label={text.session}>
              {enterprisePages.map((item) => (
                <button
                  type="button"
                  key={item}
                  aria-current={page === item ? 'page' : undefined}
                  onClick={() => navigate(item)}
                >
                  <EnterpriseIcon name={item} />
                  <span>{item === 'overview' ? text.navOverview : text.pages[item]}</span>
                </button>
              ))}
            </nav>
            <a className="wj-e-return" href="/">
              <EnterpriseIcon name="exit" />
              {text.return}
            </a>
            <div className="wj-e-sidebar-foot">
              <span className="wj-e-dot" /> Madrid, ES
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
