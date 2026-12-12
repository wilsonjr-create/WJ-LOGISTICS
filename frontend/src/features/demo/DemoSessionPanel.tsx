import { useCallback, useEffect, useRef, useState } from 'react';
import { Button } from '../../shared/components/Button';
import type { Language } from '../institutional/content';
import { DemoWorkspacePanel } from './DemoWorkspacePanel';
import { clearDemoHistoryFilters } from './demoHistoryFilters';
import { requestDemoSession } from './demoSession';
import type { DemoSession } from './demoSession';
import { clearDemoCompletions } from './demoWorkspace';

const text = {
  en: {
    title: 'Visitor session',
    intro: 'Open a temporary, isolated workspace without an account.',
    start: 'Start demo',
    end: 'End demo session',
    check: 'Check session',
    working: 'Checking your demo session…',
    active: 'Demo session active',
    expires: 'Expires at',
    ended: 'Demo session ended',
    error: 'The session could not be updated. Try again.',
  },
  pt: {
    title: 'Sessão de visitante',
    intro: 'Abra um espaço de trabalho temporário e isolado, sem cadastro.',
    start: 'Iniciar demonstração',
    end: 'Encerrar sessão da demo',
    check: 'Verificar sessão',
    working: 'Verificando a sessão da demo…',
    active: 'Sessão da demo ativa',
    expires: 'Expira às',
    ended: 'Sessão da demo encerrada',
    error: 'Não foi possível atualizar a sessão. Tente novamente.',
  },
  es: {
    title: 'Sesión de visitante',
    intro: 'Abre un espacio de trabajo temporal y aislado sin crear una cuenta.',
    start: 'Iniciar demostración',
    end: 'Cerrar sesión de la demo',
    check: 'Comprobar sesión',
    working: 'Comprobando la sesión de la demo…',
    active: 'Sesión de la demo activa',
    expires: 'Caduca a las',
    ended: 'Sesión de la demo cerrada',
    error: 'No se pudo actualizar la sesión. Inténtalo de nuevo.',
  },
} satisfies Record<Language, Record<string, string>>;

export function DemoSessionPanel({ language }: { language: Language }) {
  const copy = text[language];
  const [session, setSession] = useState<DemoSession | null>();
  const [pending, setPending] = useState(true);
  const [failed, setFailed] = useState(false);
  const [ended, setEnded] = useState(false);
  const operation = useRef(false);
  const clearSession = useCallback(() => {
    clearDemoCompletions();
    clearDemoHistoryFilters();
    setSession(null);
  }, []);

  useEffect(() => {
    const controller = new AbortController();
    requestDemoSession('GET', AbortSignal.any([controller.signal, AbortSignal.timeout(10000)]))
      .then((current) => {
        if (controller.signal.aborted) return;
        if (current) setSession(current);
        else clearSession();
      })
      .catch(() => {
        if (!controller.signal.aborted) setFailed(true);
      })
      .finally(() => {
        if (!controller.signal.aborted) setPending(false);
      });
    return () => controller.abort();
  }, [clearSession]);

  async function updateSession() {
    if (operation.current) return;
    operation.current = true;
    setPending(true);
    setFailed(false);
    const method = session === undefined ? 'GET' : session === null ? 'POST' : 'DELETE';

    try {
      const current = await requestDemoSession(method);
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

  const action = session === undefined ? copy.check : session === null ? copy.start : copy.end;

  return (
    <>
      <section className="wj-editorial-topic max-w-xl" aria-labelledby="demo-session-heading">
        <h2 id="demo-session-heading">{copy.title}</h2>
        <p>{copy.intro}</p>
        <p role="status" className="min-h-6">
          {pending ? copy.working : session ? copy.active : ended ? copy.ended : ''}
        </p>
        {session && (
          <p>
            {copy.expires}{' '}
            <time dateTime={session.expiresAt}>
              {new Date(session.expiresAt).toLocaleTimeString(
                language === 'pt' ? 'pt-BR' : language,
                {
                  hour: '2-digit',
                  minute: '2-digit',
                },
              )}
            </time>
          </p>
        )}
        {failed && <p role="alert">{copy.error}</p>}
        <Button className="mt-5" loading={pending} onClick={() => void updateSession()}>
          {action}
        </Button>
      </section>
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
