import { enterpriseLocale, madridTimeZone } from './enterpriseLocale';
import { clearDemoFleetState } from './demoFleetState';
import { clearDemoRegistry } from './demoRegistry';
import './demo-experience.css';
import { useCallback, useEffect, useRef, useState } from 'react';
import { Button } from '../../shared/components/Button';
import type { Language } from '../institutional/content';
import { DemoSpainMap } from './DemoDeliveryMap';
import { DemoWorkspacePanel } from './DemoWorkspacePanel';
import { clearDemoHistoryFilters } from './demoHistoryFilters';
import { requestDemoSession } from './demoSession';
import type { DemoSession } from './demoSession';
import { clearDemoCompletions } from './demoWorkspace';

const text = {
  en: {
    title: 'Visitor session',
    intro: 'Choose a delivery and follow its route across Spain. No account needed.',
    start: 'Start demo',
    end: 'End demo session',
    check: 'Check session',
    working: 'Checking your demo session…',
    opening: 'Opening your operations dashboard…',
    retry: 'Try again',
    active: 'Demo session active',
    expires: 'Expires at',
    ended: 'Demo session ended',
    error: 'The session could not be updated. Try again.',
  },
  pt: {
    title: 'Sessão de visitante',
    intro: 'Escolha uma entrega e acompanhe a rota pela Espanha. Sem cadastro.',
    start: 'Iniciar demonstração',
    end: 'Encerrar sessão da demo',
    check: 'Verificar sessão',
    working: 'Verificando a sessão da demo…',
    opening: 'Abrindo seu painel de operações…',
    retry: 'Tentar novamente',
    active: 'Sessão da demo ativa',
    expires: 'Expira às',
    ended: 'Sessão da demo encerrada',
    error: 'Não foi possível atualizar a sessão. Tente novamente.',
  },
  es: {
    title: 'Sesión de visitante',
    intro: 'Elige una entrega y sigue su ruta por España. Sin registro.',
    start: 'Iniciar demostración',
    end: 'Cerrar sesión de la demo',
    check: 'Comprobar sesión',
    working: 'Comprobando la sesión de la demo…',
    opening: 'Abriendo tu panel de operaciones…',
    retry: 'Intentar de nuevo',
    active: 'Sesión de la demo activa',
    expires: 'Caduca a las',
    ended: 'Sesión de la demo cerrada',
    error: 'No se pudo actualizar la sesión. Inténtalo de nuevo.',
  },
} satisfies Record<Language, Record<string, string>>;

export function DemoSessionPanel({
  language,
  autoStart = false,
}: {
  language: Language;
  autoStart?: boolean;
}) {
  const copy = text[language];
  const [session, setSession] = useState<DemoSession | null>();
  const [pending, setPending] = useState(true);
  const [failed, setFailed] = useState(false);
  const [ended, setEnded] = useState(false);
  const operation = useRef(false);
  const clearSession = useCallback(() => {
    clearDemoCompletions();
    clearDemoFleetState();
    clearDemoRegistry();
    clearDemoHistoryFilters();
    setSession(null);
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    const signal = () => AbortSignal.any([controller.signal, AbortSignal.timeout(10000)]);

    async function openSession() {
      const current = await requestDemoSession('GET', signal());
      if (controller.signal.aborted) return;
      if (current) {
        setSession(current);
        return;
      }
      clearSession();
      if (!autoStart) return;
      const created = await requestDemoSession('POST', signal());
      if (controller.signal.aborted) return;
      if (!created) throw new Error('Demo session unavailable');
      setSession(created);
    }

    void openSession()
      .catch(() => {
        if (!controller.signal.aborted) setFailed(true);
      })
      .finally(() => {
        if (!controller.signal.aborted) setPending(false);
      });
    return () => controller.abort();
  }, [autoStart, clearSession]);

  async function updateSession() {
    if (operation.current) return;
    operation.current = true;
    setPending(true);
    setFailed(false);
    const method = session === undefined ? 'GET' : session === null ? 'POST' : 'DELETE';

    try {
      let current: DemoSession | null;
      if (autoStart && !session) {
        // A retry must first reconcile a possibly successful but interrupted admission.
        current = await requestDemoSession('GET');
        if (!current) {
          clearSession();
          current = await requestDemoSession('POST');
        }
        if (!current) throw new Error('Demo session unavailable');
      } else {
        current = await requestDemoSession(method);
      }
      if (current) setSession(current);
      else clearSession();
      setEnded(method === 'DELETE');
    } catch {
      setFailed(true);
    } finally {
      operation.current = false;
      setPending(false);
    }
  }

  const action =
    autoStart && !session && failed
      ? copy.retry
      : session === undefined
        ? copy.check
        : session === null
          ? copy.start
          : copy.end;

  return (
    <>
      <div
        className={
          session || autoStart ? '' : 'grid items-start gap-4 lg:grid-cols-[minmax(0,1fr)_19rem]'
        }
      >
        {!session && !autoStart && <DemoSpainMap language={language} />}
        <section
          className={
            session
              ? 'flex flex-wrap items-center gap-x-4 gap-y-2 border-b border-wj-border pb-3 text-sm'
              : autoStart
                ? 'mx-auto mt-12 max-w-md rounded-lg border border-wj-border bg-wj-panel p-5 text-center'
                : 'rounded-lg border border-wj-border bg-wj-panel p-5'
          }
          aria-labelledby="demo-session-heading"
        >
          <h2 id="demo-session-heading" className={session ? 'sr-only' : 'text-lg font-semibold'}>
            {copy.title}
          </h2>
          {!session && !autoStart && <p className="mt-2 text-sm text-wj-silver">{copy.intro}</p>}
          <p role="status" className={session ? 'text-wj-text' : 'mt-2 text-sm text-wj-muted'}>
            {pending
              ? autoStart && !session
                ? copy.opening
                : copy.working
              : session
                ? copy.active
                : ended
                  ? copy.ended
                  : ''}
          </p>
          {session && (
            <p className="text-wj-muted">
              {copy.expires}{' '}
              <time dateTime={session.expiresAt}>
                {new Date(session.expiresAt).toLocaleTimeString(enterpriseLocale(language), {
                  timeZone: madridTimeZone,
                  hour: '2-digit',
                  minute: '2-digit',
                })}
              </time>
            </p>
          )}
          {failed && <p role="alert">{copy.error}</p>}
          {(!autoStart || session || !pending) && (
            <Button
              className={session ? 'sm:ml-auto' : 'mt-3'}
              variant={session ? 'secondary' : 'primary'}
              loading={pending}
              onClick={() => void updateSession()}
            >
              {action}
            </Button>
          )}
        </section>
      </div>
      {session && (
        <DemoWorkspacePanel
          key={session.workspaceId}
          workspaceId={session.workspaceId}
          language={language}
          onSessionLost={clearSession}
        />
      )}
    </>
  );
}
