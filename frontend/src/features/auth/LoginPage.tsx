import { useRef, useState } from 'react';
import type { FormEvent } from 'react';
import type { ReactiveSession } from './reactiveSession';
import { loginMessage } from './loginMessages';
import { useSession } from './useSession';

interface LoginPageProps {
  store: ReactiveSession;
  artwork: string;
}

export function LoginPage({ store, artwork }: LoginPageProps) {
  const session = useSession(store);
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
    <main className="wj-entry">
      <header className="wj-entry-header">
        <span className="wj-wordmark">WJ LOGISTICS</span>
        <span className="wj-header-label">EUROPEAN OPERATIONS PLATFORM</span>
      </header>

      <div className="wj-entry-grid">
        <section className="wj-intro" aria-labelledby="intro-title">
          <div className="wj-artwork">
            <img
              src={artwork}
              alt="WJ Logistics - Intelligent Transport Solutions"
              draggable={false}
            />
          </div>

          <span className="wj-eyebrow">INTELLIGENT TRANSPORT SOLUTIONS</span>
          <h1 id="intro-title">Intelligence in motion.</h1>
          <p className="wj-description">
            One platform. Complete operational control. Experience a connected European logistics
            operation.
          </p>

          <section className="wj-demo" aria-labelledby="demo-title">
            <div className="wj-section-top">
              <span className="wj-eyebrow">INTERACTIVE PRODUCT EXPERIENCE</span>
              <span className="wj-coming-soon">Coming soon</span>
            </div>

            <h2 id="demo-title">Explore Live Demo</h2>
            <p>
              Discover fleet management, dispatch, live tracking and operational intelligence. No
              account required when available.
            </p>

            <button type="button" className="wj-primary" disabled>
              Enter Live Demo
            </button>

            <small>The isolated demonstration environment is not available yet.</small>
          </section>
        </section>

        <section className="wj-workspace" aria-labelledby="workspace-title">
          <div className="wj-security-mark" aria-hidden="true">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.5">
              <path d="M12 3 4 6v6c0 5 8 9 8 9s8-4 8-9V6Z" />
              <path d="m8 12 3 3 5-6" />
            </svg>
          </div>

          <span className="wj-eyebrow">AUTHORIZED PERSONNEL</span>
          <h2 id="workspace-title">Secure Workspace</h2>

          {authenticated ? (
            <div className="wj-session">
              <p role="status">Authenticated session</p>
              <strong>{session.user.fullName}</strong>
              <p>{session.user.role}</p>
              <p>The operational dashboard is under development.</p>

              <button type="button" className="wj-secondary" disabled={busy} onClick={handleLogout}>
                Sign out
              </button>
            </div>
          ) : (
            <>
              <p className="wj-description">Sign in to your operational environment.</p>

              {session.status === 'uncertain' && (
                <p className="wj-session-notice">
                  Session unavailable. Sign in again or explicitly end the previous session.
                </p>
              )}

              <form onSubmit={handleSubmit} aria-busy={busy}>
                <label htmlFor="workspace-email">Email address</label>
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

                <label htmlFor="workspace-password">Password</label>
                <div className="wj-password">
                  <input
                    ref={passwordField}
                    id="workspace-password"
                    name="password"
                    type={showPassword ? 'text' : 'password'}
                    autoComplete="current-password"
                    placeholder="Enter your password"
                    maxLength={72}
                    required
                    disabled={busy}
                  />

                  <button
                    type="button"
                    aria-label={showPassword ? 'Hide password' : 'Show password'}
                    aria-pressed={showPassword}
                    onClick={() => setShowPassword((value) => !value)}
                    disabled={busy}
                  >
                    {showPassword ? 'Hide' : 'Show'}
                  </button>
                </div>

                <button type="submit" className="wj-secondary" disabled={busy}>
                  {busy ? 'Please wait...' : 'Sign in to workspace'}
                </button>
              </form>

              {session.status === 'uncertain' && (
                <button
                  type="button"
                  className="wj-text-button"
                  disabled={busy}
                  onClick={handleLogout}
                >
                  End previous session
                </button>
              )}
            </>
          )}

          {error && (
            <p role="alert" className="wj-error">
              {error}
            </p>
          )}

          <div className="wj-security-note">
            <span className="wj-dot" />
            <span>Secure authentication</span>
          </div>
        </section>
      </div>

      <footer className="wj-entry-footer">
        <span>2026 WJ Logistics</span>
        <span>Fleet / Dispatch / Tracking / Finance</span>
      </footer>
    </main>
  );
}
