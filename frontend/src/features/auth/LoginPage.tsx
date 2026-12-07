import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { ReactiveSession } from './reactiveSession';
import { loginMessage } from './loginMessages';
import { useSession } from './useSession';
import { readLanguage, saveLanguage } from '../institutional/language';
import { workspaceText } from './workspaceCopy';

interface LoginPageProps {
  store: ReactiveSession;
  artwork: string;
}

export function LoginPage({ store, artwork }: LoginPageProps) {
  const session = useSession(store);
  const [language, setLanguage] = useState(readLanguage);
  const t = (text: string) => workspaceText(language, text);

  useEffect(() => {
    document.documentElement.lang = language;
    document.title = `WJ Logistics | ${workspaceText(language, 'Secure Workspace')}`;
  }, [language]);
  const passwordField = useRef<HTMLInputElement>(null);
  const inFlight = useRef(false);
  const [showPassword, setShowPassword] = useState(false);
  const [working, setWorking] = useState(false);
  const [error, setError] = useState('');

  const busy =
    working ||
    session.status === 'authenticating' ||
    session.status === 'refreshing' ||
    session.status === 'signing-out';

  async function perform(operation: () => Promise<void>) {
    if (inFlight.current) return;

    inFlight.current = true;
    setWorking(true);
    setError('');

    try {
      await operation();
    } catch (failure) {
      setError(loginMessage(failure));
    } finally {
      inFlight.current = false;
      setWorking(false);
    }
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();

    if (inFlight.current) return;

    const data = new FormData(event.currentTarget);

    const credentials = {
      email: String(data.get('email') ?? '').trim(),
      password: String(data.get('password') ?? ''),
    };

    if (passwordField.current) {
      passwordField.current.value = '';
    }

    setShowPassword(false);

    void perform(() => store.login(credentials));
  }

  function handleLogout() {
    void perform(async () => {
      try {
        await store.logout();
      } catch {
        setError('Server sign-out was not confirmed. Please sign out again.');
      }
    });
  }

  const authenticated = session.status === 'authenticated';

  return (
    <div className="wj-entry">
      <header className="wj-entry-header">
        <a href="/#home" className="wj-workspace-brand" aria-label="WJ Logistics">
          <img src="/brand/wj-mark.svg" alt="" width="70" height="43" />
          <span>
            <strong>WJ LOGISTICS</strong>
            <small>INTELLIGENT TRANSPORT SOLUTIONS</small>
          </span>
        </a>

        <div className="wj-entry-navigation flex flex-wrap items-center gap-4">
          <a href="/#home" className="wj-back-home">
            <span aria-hidden="true">←</span> {t('Home')}
          </a>

          <div className="wj-language-premium select-none" role="group" aria-label={t('Language')}>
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
            {(['pt', 'en', 'es'] as const).map((value) => (
              <button
                key={value}
                type="button"
                lang={value}
                aria-pressed={language === value}
                onClick={() => {
                  saveLanguage(value);
                  setLanguage(value);
                }}
              >
                {value.toUpperCase()}
              </button>
            ))}
          </div>
        </div>
      </header>

      <main className="wj-entry-grid">
        <section className="wj-intro" aria-labelledby="intro-title">
          <img
            className="wj-workspace-photo"
            src={artwork}
            alt="WJ Logistics - Intelligent Transport Solutions"
            draggable={false}
          />
          <div className="wj-workspace-shade" />
          <div className="wj-intro-content">
            <span className="wj-eyebrow">{t('EUROPEAN OPERATIONS PLATFORM')}</span>
            <h2 id="intro-title">{t('Intelligence in motion.')}</h2>
            <p>{t('One platform. Connected logistics operations.')}</p>
          </div>
        </section>

        <section className="wj-workspace" aria-labelledby="workspace-title">
          <div className="wj-workspace-inner">
            <div className="wj-security-mark" aria-hidden="true">
              <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5">
                <path d="M12 3 4 6v6c0 5 8 9 8 9s8-4 8-9V6Z" />
                <path d="m8 12 3 3 5-6" />
              </svg>
            </div>

            <span className="wj-eyebrow">{t('AUTHORIZED PERSONNEL')}</span>
            <h1 id="workspace-title">{t('Secure Workspace')}</h1>

            {authenticated ? (
              <div className="wj-session">
                <p role="status">{t('Authenticated session')}</p>
                <strong>{session.user.fullName}</strong>
                <p>{session.user.role}</p>
                <p>{t('The operational dashboard is under development.')}</p>

                <button
                  type="button"
                  className="wj-secondary"
                  disabled={busy}
                  onClick={handleLogout}
                >
                  {t('Sign out')}
                </button>
              </div>
            ) : (
              <>
                <p className="wj-description">{t('Sign in to your operational environment.')}</p>

                {session.status === 'uncertain' && (
                  <p className="wj-session-notice">
                    {t(
                      'Session unavailable. Sign in again or explicitly end the previous session.',
                    )}
                  </p>
                )}

                <form onSubmit={handleSubmit} aria-busy={busy}>
                  <label htmlFor="workspace-email">{t('Email address')}</label>
                  <input
                    id="workspace-email"
                    name="email"
                    type="email"
                    autoComplete="username"
                    placeholder="name@company.com"
                    maxLength={254}
                    required
                    disabled={busy}
                  />

                  <label htmlFor="workspace-password">{t('Password')}</label>
                  <div className="wj-password">
                    <input
                      ref={passwordField}
                      id="workspace-password"
                      name="password"
                      type={showPassword ? 'text' : 'password'}
                      autoComplete="current-password"
                      placeholder={t('Enter your password')}
                      maxLength={72}
                      required
                      disabled={busy}
                    />

                    <button
                      type="button"
                      aria-label={t(showPassword ? 'Hide password' : 'Show password')}
                      aria-pressed={showPassword}
                      onClick={() => setShowPassword((value) => !value)}
                      disabled={busy}
                    >
                      {t(showPassword ? 'Hide' : 'Show')}
                    </button>
                  </div>

                  <button
                    type="submit"
                    className="wj-secondary select-none motion-safe:hover:-translate-y-0.5 motion-safe:active:translate-y-0"
                    disabled={busy}
                  >
                    {busy && <span className="wj-workspace-spinner" aria-hidden="true" />}
                    {t(busy ? 'Please wait...' : 'Sign in to workspace')}
                  </button>
                </form>

                {session.status === 'uncertain' && (
                  <button
                    type="button"
                    className="wj-text-button"
                    disabled={busy}
                    onClick={handleLogout}
                  >
                    {t('End previous session')}
                  </button>
                )}
              </>
            )}

            {error && (
              <p role="alert" className="wj-error">
                {t(error)}
              </p>
            )}

            <div className="wj-security-note">
              <span className="wj-dot" />
              <span>{t('Secure authentication')}</span>
            </div>

            {!authenticated && (
              <div className="wj-workspace-demo">
                <a href="/demo">
                  {t('Explore Live Demo')} <span aria-hidden="true">↗</span>
                </a>
                <p>{t('The isolated demonstration environment is not available yet.')}</p>
              </div>
            )}
          </div>
        </section>
      </main>

      <footer className="wj-entry-footer">
        <span>2026 WJ Logistics</span>
        <span>{t('Fleet / Dispatch / Tracking / Finance')}</span>
      </footer>
    </div>
  );
}
