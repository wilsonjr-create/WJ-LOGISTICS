import { act, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { afterEach, describe, expect, it, vi } from 'vitest';
import { DemoSessionPanel } from './DemoSessionPanel';
import { readDemoHistoryFilters, writeDemoHistoryFilters } from './demoHistoryFilters';
import { requestDemoSession } from './demoSession';
import { readDemoCompletions, rememberDemoCompletion } from './demoWorkspace';

const session = {
  workspaceId: '00000000-0000-4000-8000-000000000001',
  expiresAt: '2027-01-01T00:30:00Z',
};
const delivery = {
  id: '0e2113b5-9492-3ce5-983f-8656c5a5cb13',
  reference: 'WJ-00000000-01',
  origin: 'Madrid',
  destination: 'Valencia',
  status: 'IN_TRANSIT',
};
const workspace = { workspaceId: session.workspaceId, deliveries: [delivery] };
const route = {
  workspaceId: session.workspaceId,
  delivery,
  stops: ['Madrid', 'Tarancón', 'Valencia'],
  path: [
    { longitude: -3.70256, latitude: 40.4165 },
    { longitude: -3.00731, latitude: 40.00851 },
    { longitude: -0.37966, latitude: 39.47391 },
  ],
  progress: 0.36,
};

function json(status: number, body: unknown = session) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  });
}

afterEach(() => {
  vi.unstubAllGlobals();
  sessionStorage.clear();
});

describe('Live Demo session', () => {
  it('opens and closes a session using the same-origin cookie boundary', async () => {
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 401 }))
      .mockResolvedValueOnce(json(201))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    vi.stubGlobal('fetch', (path: string, init: RequestInit) =>
      path === '/api/demo/v1/workspace' ? Promise.resolve(json(200, workspace)) : fetch(path, init),
    );

    render(<DemoSessionPanel language="pt" />);
    expect(screen.getByRole('img', { name: 'Mapa da Espanha' })).toBeVisible();
    fireEvent.click(await screen.findByRole('button', { name: 'Iniciar demonstração' }));
    expect(await screen.findByText('Sessão da demo ativa')).toBeVisible();
    expect(screen.getByText('Expira às')).toBeVisible();
    expect(await screen.findByText('Madrid → Valencia')).toBeVisible();
    const deliveries = screen.getByRole('region', { name: 'Entregas' });
    expect(within(deliveries).getByRole('img', { name: 'Mapa da Espanha' })).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'Encerrar sessão da demo' }));
    expect(await screen.findByText('Sessão da demo encerrada')).toBeVisible();
    expect(screen.queryByText('Madrid → Valencia')).not.toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Mapa da Espanha' })).toBeVisible();

    expect(fetch.mock.calls.map(([path]) => path)).toEqual(Array(3).fill('/api/demo/v1/session'));
    expect(fetch.mock.calls.map(([, init]) => init.method)).toEqual(['GET', 'POST', 'DELETE']);
    expect(fetch).toHaveBeenNthCalledWith(
      2,
      '/api/demo/v1/session',
      expect.objectContaining({
        mode: 'same-origin',
        credentials: 'same-origin',
        headers: { 'X-WJ-Demo-Request': '1' },
        redirect: 'error',
      }),
    );
  });

  it('restores an active session and allows logout to be retried after an outage', async () => {
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(new Response(null, { status: 503 }))
      .mockResolvedValueOnce(new Response(null, { status: 401 }));
    vi.stubGlobal('fetch', (path: string, init: RequestInit) =>
      path === '/api/demo/v1/workspace' ? Promise.resolve(json(200, workspace)) : fetch(path, init),
    );

    render(<DemoSessionPanel language="en" />);
    fireEvent.click(await screen.findByRole('button', { name: 'End demo session' }));
    expect(await screen.findByRole('alert')).toBeVisible();
    expect(screen.getByText('Demo session active')).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'End demo session' }));
    expect(await screen.findByText('Demo session ended')).toBeVisible();
  });

  it('allows a failed initial check to be retried before admission', async () => {
    const fetch = vi.fn().mockRejectedValueOnce(new Error('offline'));
    fetch.mockResolvedValueOnce(new Response(null, { status: 401 }));
    vi.stubGlobal('fetch', fetch);

    render(<DemoSessionPanel language="en" />);
    expect(await screen.findByRole('alert')).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'Check session' }));
    expect(await screen.findByRole('button', { name: 'Start demo' })).toBeEnabled();
    expect(fetch.mock.calls.map(([, init]) => init.method)).toEqual(['GET', 'GET']);
  });

  it('reconciles an existing session after an admission conflict', async () => {
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(new Response(null, { status: 409 }))
      .mockResolvedValueOnce(json(200));
    vi.stubGlobal('fetch', fetch);

    await expect(requestDemoSession('POST')).resolves.toEqual(session);
    expect(fetch.mock.calls.map(([, init]) => init.method)).toEqual(['POST', 'GET']);
  });

  it('returns to the entry screen if the workspace request reports an expired session', async () => {
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(new Response(null, { status: 401 }));
    vi.stubGlobal('fetch', fetch);
    render(<DemoSessionPanel language="en" />);
    expect(await screen.findByRole('button', { name: 'Start demo' })).toBeEnabled();
    expect(screen.queryByRole('heading', { name: 'Operations overview' })).not.toBeInTheDocument();
  });

  it('allows the workspace to be retried after an unrelated or malformed response', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(json(200))
        .mockResolvedValueOnce(json(200, { ...workspace, workspaceId: 'another-visitor' }))
        .mockResolvedValueOnce(json(200, { ...workspace, deliveries: [null] }))
        .mockResolvedValueOnce(json(200, workspace)),
    );
    render(<DemoSessionPanel language="en" />);
    const retry = () => screen.findByRole('button', { name: 'Try again' });
    fireEvent.click(await retry());
    fireEvent.click(await retry());
    expect(await screen.findByText('Madrid → Valencia')).toBeVisible();
  });

  it('loads a selected delivery on demand and displays the authorized itinerary and status', async () => {
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(json(200, workspace))
      .mockResolvedValueOnce(json(200, route));
    vi.stubGlobal('fetch', fetch);
    render(<DemoSessionPanel language="pt" />);

    const row = await screen.findByRole('button', { name: /WJ-00000000-01/ });
    expect(fetch).toHaveBeenCalledTimes(2);
    fireEvent.click(row);
    expect(row).toHaveAttribute('aria-expanded', 'true');
    expect(await screen.findByText('Tarancón')).toBeVisible();
    expect(screen.getByText('Status · Em trânsito')).toBeVisible();
    expect(screen.getByRole('img', { name: /Mapa da Espanha peninsular.*36%/ })).toBeVisible();
    expect(fetch).toHaveBeenNthCalledWith(
      3,
      `/api/demo/v1/workspace/deliveries/${delivery.id}`,
      expect.objectContaining({ method: 'GET', credentials: 'same-origin' }),
    );
    fireEvent.click(row);
    expect(row).toHaveAttribute('aria-expanded', 'false');
    expect(screen.queryByText('Tarancón')).not.toBeInTheDocument();
  });

  it('restores the arrival, history filters and collapsed panel after reload, then clears them at logout', async () => {
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(
      {} as CanvasRenderingContext2D,
    );
    vi.stubGlobal(
      'ResizeObserver',
      class {
        observe() {}
        disconnect() {}
      },
    );
    const frame = vi.fn<(callback: FrameRequestCallback) => number>().mockReturnValue(1);
    vi.stubGlobal('requestAnimationFrame', frame);
    vi.stubGlobal('cancelAnimationFrame', vi.fn());
    const other = {
      ...delivery,
      id: '8b5a87df-d21f-4c8d-bab4-8cc80196cb57',
      reference: 'WJ-00000000-02',
    };
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(json(200, { ...workspace, deliveries: [delivery, other] }))
      .mockResolvedValueOnce(json(200, route))
      .mockResolvedValueOnce(json(200, route));
    vi.stubGlobal('fetch', fetch);
    const { unmount } = render(<DemoSessionPanel language="pt" />);

    const row = await screen.findByRole('button', { name: /WJ-00000000-01/ });
    const otherRow = screen.getByRole('button', { name: /WJ-00000000-02/ });
    fireEvent.click(row);
    expect(await screen.findByText('Status · Em trânsito')).toBeVisible();
    expect(row).toHaveTextContent('Em trânsito');
    await waitFor(() => expect(frame).toHaveBeenCalledTimes(1));
    const beforeArrival = Date.now();
    act(() => frame.mock.calls[0]?.[0](performance.now() + 12_000));

    expect(screen.getByText('Status · Entregue')).toBeVisible();
    expect(row).toHaveTextContent('Entregue');
    expect(otherRow).toHaveTextContent('Em trânsito');
    expect(screen.getByText('Entregues', { selector: 'dt' }).parentElement).toHaveTextContent('1');
    const arrival = readDemoCompletions(session.workspaceId).get(delivery.id) ?? '';
    const history = () => screen.getByRole('region', { name: 'Histórico de entregas concluídas' });
    expect(Date.parse(arrival)).toBeGreaterThanOrEqual(beforeArrival);
    expect(Date.parse(arrival)).toBeLessThanOrEqual(Date.now());
    expect(within(history()).getByRole('listitem')).toHaveTextContent(delivery.reference);
    expect(history().querySelector('time')).toHaveAttribute('datetime', arrival);

    fireEvent.click(row);
    fireEvent.click(row);
    expect(
      await screen.findByRole('img', { name: /Mapa da Espanha peninsular.*100%/ }),
    ).toBeVisible();
    expect(screen.getByText('Status · Entregue')).toBeVisible();
    expect(screen.queryByRole('button', { name: 'Pausar simulação' })).not.toBeInTheDocument();
    expect(fetch.mock.calls.every(([, init]) => init.method === 'GET')).toBe(true);

    const date = new Intl.DateTimeFormat('sv-SE').format(new Date(arrival));
    const historyControls = () => {
      const panel = within(history());
      return {
        search: panel.getByRole('searchbox'),
        from: panel.getByLabelText('Data inicial'),
        to: panel.getByLabelText('Data final'),
        sort: panel.getByRole('combobox', { name: 'Ordenar por chegada' }),
      };
    };
    const beforeReload = historyControls();
    fireEvent.change(beforeReload.search, { target: { value: delivery.reference } });
    fireEvent.change(beforeReload.from, { target: { value: date } });
    fireEvent.change(beforeReload.to, { target: { value: date } });
    fireEvent.change(beforeReload.sort, { target: { value: 'oldest' } });
    fireEvent.click(within(history()).getByRole('button', { name: 'Recolher filtros' }));

    unmount();
    fetch
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(json(200, { ...workspace, deliveries: [delivery, other] }))
      .mockResolvedValueOnce(json(200, route))
      .mockResolvedValueOnce(new Response(null, { status: 204 }));
    render(<DemoSessionPanel language="pt" />);

    const deliveries = await screen.findByRole('region', { name: 'Entregas' });
    const restored = within(deliveries).getByRole('button', { name: /WJ-00000000-01/ });
    expect(restored).toHaveTextContent('Entregue');
    expect(screen.getByRole('button', { name: /WJ-00000000-02/ })).toHaveTextContent('Em trânsito');
    expect(screen.getByText('Entregues', { selector: 'dt' }).parentElement).toHaveTextContent('1');
    expect(history().querySelector('time')).toHaveAttribute('datetime', arrival);
    const collapsedHistory = within(history());
    const expand = collapsedHistory.getByRole('button', { name: 'Expandir filtros' });
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    expect(collapsedHistory.queryByRole('searchbox')).not.toBeInTheDocument();
    expect(collapsedHistory.getByText(delivery.reference, { selector: 'dd' })).toBeVisible();
    fireEvent.click(expand);
    const afterReload = historyControls();
    expect(afterReload.search).toHaveValue(delivery.reference);
    expect(afterReload.from).toHaveValue(date);
    expect(afterReload.to).toHaveValue(date);
    expect(afterReload.sort).toHaveValue('oldest');
    fireEvent.click(restored);
    expect(
      await screen.findByRole('img', { name: /Mapa da Espanha peninsular.*100%/ }),
    ).toBeVisible();
    expect(screen.getByText('Status · Entregue')).toBeVisible();
    fireEvent.click(screen.getByRole('button', { name: 'Encerrar sessão da demo' }));
    expect(await screen.findByText('Sessão da demo encerrada')).toBeVisible();
    expect(readDemoCompletions(session.workspaceId).size).toBe(0);
    expect(readDemoHistoryFilters(session.workspaceId)).toEqual({
      search: '',
      arrivalStart: '',
      arrivalEnd: '',
      newestFirst: true,
      panelExpanded: true,
    });
    expect(
      screen.queryByRole('region', { name: 'Histórico de entregas concluídas' }),
    ).not.toBeInTheDocument();
  });

  it('supports scoped shortcuts for Undo and Redo after reloading the same session', async () => {
    const fetch = vi
      .fn()
      .mockImplementation((path: string) =>
        Promise.resolve(path.endsWith('/workspace') ? json(200, workspace) : json(200)),
      );
    vi.stubGlobal('fetch', fetch);
    const { unmount } = render(<DemoSessionPanel language="pt" />);
    const history = async () =>
      within(await screen.findByRole('region', { name: 'Histórico de entregas concluídas' }));

    const beforeReload = await history();
    fireEvent.change(beforeReload.getByRole('searchbox'), { target: { value: 'Valencia' } });
    fireEvent.change(beforeReload.getByLabelText('Data inicial'), {
      target: { value: '2026-12-10' },
    });
    fireEvent.change(beforeReload.getByLabelText('Data final'), {
      target: { value: '2026-12-11' },
    });
    fireEvent.change(beforeReload.getByRole('combobox', { name: 'Ordenar por chegada' }), {
      target: { value: 'oldest' },
    });
    fireEvent.click(beforeReload.getByRole('button', { name: 'Recolher filtros' }));
    fireEvent.click(beforeReload.getByRole('button', { name: 'Restaurar filtros padrão' }));
    expect(beforeReload.getByRole('button', { name: 'Desfazer' })).toHaveFocus();

    unmount();
    const { unmount: unmountReloaded } = render(<DemoSessionPanel language="pt" />);
    const afterReload = await history();
    const undo = afterReload.getByRole('button', { name: 'Desfazer' });
    const expand = afterReload.getByRole('button', { name: 'Expandir filtros' });
    expect(undo).not.toHaveFocus();
    expect(undo).toHaveAttribute('aria-keyshortcuts', 'Control+Z');
    expect(afterReload.getByText('Sem busca', { selector: 'dd' })).toBeVisible();

    const endSession = screen.getByRole('button', { name: 'Encerrar sessão da demo' });
    expect(fireEvent.keyDown(endSession, { key: 'z', ctrlKey: true })).toBe(true);
    expect(fireEvent.keyDown(expand, { key: 'y', ctrlKey: true })).toBe(true);
    expect(fireEvent.keyDown(expand, { key: 'z', ctrlKey: true, altKey: true })).toBe(true);
    expect(undo).toBeVisible();
    expect(fireEvent.keyDown(expand, { key: 'z', ctrlKey: true })).toBe(false);
    expect(afterReload.queryByRole('button', { name: 'Desfazer' })).not.toBeInTheDocument();
    expect(afterReload.getByRole('button', { name: 'Refazer' })).toHaveFocus();
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    fireEvent.click(expand);
    const search = afterReload.getByRole('searchbox');
    expect(fireEvent.keyDown(search, { key: 'y', ctrlKey: true })).toBe(true);
    expect(afterReload.getByRole('button', { name: 'Refazer' })).toBeVisible();
    expect(search).toHaveValue('Valencia');
    expect(afterReload.getByLabelText('Data inicial')).toHaveValue('2026-12-10');
    expect(afterReload.getByLabelText('Data final')).toHaveValue('2026-12-11');
    expect(afterReload.getByRole('combobox', { name: 'Ordenar por chegada' })).toHaveValue(
      'oldest',
    );
    expect(readDemoHistoryFilters(session.workspaceId).filtersBeforeReset).toBeUndefined();
    fireEvent.click(afterReload.getByRole('button', { name: 'Recolher filtros' }));

    unmountReloaded();
    render(<DemoSessionPanel language="pt" />);
    const restoredRedo = await history();
    const redo = restoredRedo.getByRole('button', { name: 'Refazer' });
    expect(redo).not.toHaveFocus();
    expect(redo).toHaveAttribute('aria-keyshortcuts', 'Control+Y');
    expect(fireEvent.keyDown(redo, { key: 'y', ctrlKey: true })).toBe(false);
    expect(restoredRedo.queryByRole('button', { name: 'Refazer' })).not.toBeInTheDocument();
    expect(restoredRedo.getByRole('button', { name: 'Desfazer' })).toHaveFocus();
    expect(restoredRedo.getByRole('button', { name: 'Expandir filtros' })).toHaveAttribute(
      'aria-expanded',
      'false',
    );
    fireEvent.click(restoredRedo.getByRole('button', { name: 'Expandir filtros' }));
    expect(restoredRedo.getByRole('searchbox')).toHaveValue('');
    expect(restoredRedo.getByLabelText('Data inicial')).toHaveValue('');
    expect(restoredRedo.getByLabelText('Data final')).toHaveValue('');
    expect(restoredRedo.getByRole('combobox', { name: 'Ordenar por chegada' })).toHaveValue(
      'newest',
    );
    expect(fetch).toHaveBeenCalledTimes(6);
  });

  it('ignores delivery completions, history filters and undo from a different workspace', async () => {
    const otherWorkspaceId = '00000000-0000-4000-8000-000000000002';
    rememberDemoCompletion(otherWorkspaceId, delivery.id, '2026-12-11T15:20:00.000Z');
    writeDemoHistoryFilters(otherWorkspaceId, {
      search: 'Outra sessão',
      arrivalStart: '2026-12-10',
      arrivalEnd: '2026-12-11',
      newestFirst: false,
      panelExpanded: false,
      filtersBeforeReset: {
        search: 'Busca anterior',
        arrivalStart: '2026-12-09',
        arrivalEnd: '2026-12-10',
        newestFirst: false,
      },
    });
    vi.stubGlobal(
      'fetch',
      vi.fn().mockResolvedValueOnce(json(200)).mockResolvedValueOnce(json(200, workspace)),
    );
    render(<DemoSessionPanel language="pt" />);

    expect(await screen.findByRole('button', { name: /WJ-00000000-01/ })).toHaveTextContent(
      'Em trânsito',
    );
    const history = within(
      screen.getByRole('region', { name: 'Histórico de entregas concluídas' }),
    );
    expect(history.getByRole('searchbox')).toHaveValue('');
    expect(history.getByLabelText('Data inicial')).toHaveValue('');
    expect(history.getByLabelText('Data final')).toHaveValue('');
    expect(history.getByRole('combobox', { name: 'Ordenar por chegada' })).toHaveValue('newest');
    expect(history.queryByRole('button', { name: 'Desfazer' })).not.toBeInTheDocument();
    expect(history.getByRole('button', { name: 'Recolher filtros' })).toHaveAttribute(
      'aria-expanded',
      'true',
    );
    expect(screen.getByText('Entregues', { selector: 'dt' }).parentElement).toHaveTextContent('0');
    expect(screen.getByText('0 entregas encontradas')).toBeVisible();
  });

  it('keeps older saved filters and defaults their panel to expanded', () => {
    const filters = {
      search: 'Valencia',
      arrivalStart: '2026-12-10',
      arrivalEnd: '2026-12-11',
      newestFirst: false,
    };
    sessionStorage.setItem(
      'wj-logistics-demo-history-filters-v1',
      JSON.stringify({ workspaceId: session.workspaceId, ...filters }),
    );
    expect(readDemoHistoryFilters(session.workspaceId)).toEqual({
      ...filters,
      panelExpanded: true,
    });
  });

  it('keeps older completions without inventing arrival times', async () => {
    const recent = {
      ...delivery,
      id: '8b5a87df-d21f-4c8d-bab4-8cc80196cb57',
      reference: 'WJ-00000000-02',
    };
    sessionStorage.setItem(
      'wj-logistics-demo-completions-v1',
      JSON.stringify({
        workspaceId: session.workspaceId,
        deliveryIds: [delivery.id],
      }),
    );
    const arrival = '2026-12-11T15:20:00.000Z';
    rememberDemoCompletion(session.workspaceId, recent.id, arrival);
    rememberDemoCompletion(session.workspaceId, recent.id, '2026-12-11T15:30:00.000Z');
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(json(200))
        .mockResolvedValueOnce(json(200, { ...workspace, deliveries: [delivery, recent] })),
    );
    render(<DemoSessionPanel language="pt" />);

    const history = await screen.findByRole('region', { name: 'Histórico de entregas concluídas' });
    const rows = within(history).getAllByRole('listitem');
    expect(rows).toHaveLength(2);
    expect(rows[0]).toHaveTextContent(recent.reference);
    expect(rows[0]?.querySelector('time')).toHaveAttribute('datetime', arrival);
    expect(rows[1]).toHaveTextContent(delivery.reference);
    expect(rows[1]).toHaveTextContent('Horário de chegada não registrado');
  });

  it('opens a completed route from its history row and shows the original arrival in the detail', async () => {
    vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(null);
    const arrival = '2026-12-11T15:20:00.000Z';
    rememberDemoCompletion(session.workspaceId, delivery.id, arrival);
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(json(200, workspace))
      .mockResolvedValueOnce(json(200, route))
      .mockResolvedValueOnce(json(200, route));
    vi.stubGlobal('fetch', fetch);
    render(<DemoSessionPanel language="pt" />);

    const history = await screen.findByRole('region', { name: 'Histórico de entregas concluídas' });
    const action = within(history).getByRole('button', { name: 'Ver rota · WJ-00000000-01' });
    expect(fetch).toHaveBeenCalledTimes(2);
    fireEvent.click(action);
    const detail = within(history).getByRole('region', { name: 'Rota simulada' });
    expect(
      await within(detail).findByRole('img', { name: /Mapa da Espanha peninsular.*100%/ }),
    ).toBeVisible();
    expect(within(detail).getByText('Tarancón')).toBeVisible();
    expect(within(detail).getByText('Status · Entregue')).toBeVisible();
    expect(detail.querySelector('time')).toHaveAttribute('datetime', arrival);
    expect(action).toHaveAttribute('aria-expanded', 'true');
    expect(fetch).toHaveBeenNthCalledWith(
      3,
      `/api/demo/v1/workspace/deliveries/${delivery.id}`,
      expect.objectContaining({ method: 'GET', credentials: 'same-origin' }),
    );

    const deliveries = screen.getByRole('region', { name: 'Entregas' });
    fireEvent.click(within(deliveries).getByRole('button', { name: /WJ-00000000-01/ }));
    expect(
      within(history).queryByRole('region', { name: 'Rota simulada' }),
    ).not.toBeInTheDocument();
    expect(action).toHaveAttribute('aria-expanded', 'false');
    expect(
      await within(deliveries).findByRole('img', { name: /Mapa da Espanha peninsular.*100%/ }),
    ).toBeVisible();
  });

  it('filters only completed deliveries by partial code or destination in the visitor history', async () => {
    const first = { ...delivery, destination: 'Córdoba', status: 'DELIVERED' };
    const second = {
      ...first,
      id: '8b5a87df-d21f-4c8d-bab4-8cc80196cb57',
      reference: 'WJ-00000000-02',
      origin: 'Córdoba',
      destination: 'Bilbao',
    };
    const inTransit = {
      ...delivery,
      id: '29a1cc74-4cb3-4863-b3f9-7a31cca2b89d',
      reference: 'WJ-00000000-03',
      destination: 'Córdoba',
    };
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(json(200, { ...workspace, deliveries: [first, second, inTransit] }));
    vi.stubGlobal('fetch', fetch);
    render(<DemoSessionPanel language="pt" />);

    const history = within(
      await screen.findByRole('region', { name: 'Histórico de entregas concluídas' }),
    );
    const search = history.getByRole('searchbox', {
      name: 'Buscar por código ou cidade de destino',
    });
    const actions = () => history.queryAllByRole('button', { name: /Ver rota/ });
    const count = history.getByRole('status');
    expect(actions()).toHaveLength(2);
    expect(count).toHaveTextContent('2 entregas encontradas');

    fireEvent.change(search, { target: { value: '  corDOb  ' } });
    expect(actions()).toHaveLength(1);
    expect(count).toHaveTextContent('1 entrega encontrada');
    expect(actions()[0]).toHaveAccessibleName(`Ver rota · ${first.reference}`);

    fireEvent.change(search, { target: { value: 'wj-00000000-02' } });
    expect(actions()).toHaveLength(1);
    expect(actions()[0]).toHaveAccessibleName(`Ver rota · ${second.reference}`);

    fireEvent.change(search, { target: { value: inTransit.reference } });
    expect(actions()).toHaveLength(0);
    expect(count).toHaveTextContent('0 entregas encontradas');

    fireEvent.change(search, { target: { value: '' } });
    expect(actions()).toHaveLength(2);
    expect(count).toHaveTextContent('2 entregas encontradas');
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it('sorts recorded arrivals in either direction and combines the period with text', async () => {
    const fixtures = [
      { ...delivery, destination: 'Córdoba' },
      {
        ...delivery,
        id: '8b5a87df-d21f-4c8d-bab4-8cc80196cb57',
        reference: 'WJ-00000000-02',
        destination: 'Bilbao',
      },
      {
        ...delivery,
        id: '29a1cc74-4cb3-4863-b3f9-7a31cca2b89d',
        reference: 'WJ-00000000-03',
        destination: 'Córdoba',
      },
      {
        ...delivery,
        id: '4dc6a3e3-60c7-4926-b910-764dd94289e8',
        reference: 'WJ-00000000-04',
        status: 'DELIVERED',
      },
    ];
    fixtures.slice(0, 3).forEach(({ id }, index) => {
      const arrivals = [
        new Date(2026, 11, 11),
        new Date(2026, 11, 11, 23, 59, 59),
        new Date(2026, 11, 12),
      ];
      const arrival = arrivals[index];
      if (arrival) rememberDemoCompletion(session.workspaceId, id, arrival.toISOString());
    });
    const fetch = vi
      .fn()
      .mockResolvedValueOnce(json(200))
      .mockResolvedValueOnce(json(200, { ...workspace, deliveries: fixtures }));
    vi.stubGlobal('fetch', fetch);
    render(<DemoSessionPanel language="pt" />);

    const history = within(
      await screen.findByRole('region', { name: 'Histórico de entregas concluídas' }),
    );
    const start = history.getByLabelText('Data inicial');
    const end = history.getByLabelText('Data final');
    const search = history.getByRole('searchbox');
    const sort = history.getByRole('combobox', { name: 'Ordenar por chegada' });
    const exportButton = history.getByRole('button', { name: 'Exportar' });
    const clearSearch = history.getByRole('button', { name: 'Limpar busca' });
    const clearPeriod = history.getByRole('button', { name: 'Limpar período' });
    const clearFilters = history.getByRole('button', { name: 'Limpar filtros' });
    const restoreSort = history.getByRole('button', { name: 'Restaurar ordenação padrão' });
    const restoreDefaults = history.getByRole('button', { name: 'Restaurar filtros padrão' });
    const summaryValue = (label: string) =>
      history.getByText(label, { selector: 'dt' }).nextElementSibling;
    const periodSummary = () => summaryValue('Período aplicado');
    const codes = () =>
      history
        .queryAllByRole('button', { name: /Ver rota/ })
        .map((item) => item.getAttribute('aria-label'));
    const action = (code: string) => 'Ver rota · WJ-00000000-' + code;
    expect(sort).toHaveValue('newest');
    expect(clearSearch).toBeDisabled();
    expect(clearPeriod).toBeDisabled();
    expect(clearFilters).toBeDisabled();
    expect(restoreSort).toBeDisabled();
    expect(restoreDefaults).toBeDisabled();
    expect(history.queryByRole('button', { name: 'Desfazer' })).not.toBeInTheDocument();
    expect(periodSummary()).toHaveTextContent('Sem filtro de período');
    expect(summaryValue('Busca')).toHaveTextContent('Sem busca');
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais recentes primeiro');
    expect(summaryValue('Resultados')).toContainElement(history.getByRole('status'));
    expect(summaryValue('Resultados')).toHaveTextContent('4 entregas encontradas');
    expect(codes()).toEqual([action('03'), action('02'), action('01'), action('04')]);
    fireEvent.change(sort, { target: { value: 'oldest' } });
    expect(clearFilters).toBeDisabled();
    expect(restoreDefaults).toBeEnabled();
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais antigas primeiro');
    expect(codes()).toEqual([action('01'), action('02'), action('03'), action('04')]);
    expect(exportButton).toBeEnabled();
    fireEvent.keyDown(exportButton, { key: 'ArrowDown' });
    const menu = within(history.getByRole('menu', { name: 'Exportar' }));
    const csv = menu.getByRole('menuitem', { name: 'CSV' });
    const pdf = menu.getByRole('menuitem', { name: 'PDF' });
    expect(csv).toHaveFocus();
    expect(menu.getByRole('menuitem', { name: 'Excel (.xlsx)' })).toBeVisible();
    fireEvent.keyDown(csv, { key: 'ArrowDown' });
    expect(pdf).toHaveFocus();
    fireEvent.keyDown(pdf, { key: 'Escape' });
    expect(exportButton).toHaveFocus();
    expect(history.queryByRole('menu')).not.toBeInTheDocument();

    fireEvent.change(end, { target: { value: '2026-12-11' } });
    expect(periodSummary()).toHaveTextContent('Personalizado · Até 11/12/2026');
    expect(codes()).toEqual([action('01'), action('02')]);
    expect(summaryValue('Resultados')).toHaveTextContent('2 entregas encontradas');
    fireEvent.change(start, { target: { value: '2026-12-11' } });
    expect(codes()).toEqual([action('01'), action('02')]);
    fireEvent.change(sort, { target: { value: 'newest' } });
    expect(codes()).toEqual([action('02'), action('01')]);
    fireEvent.change(search, { target: { value: '  Córdoba  ' } });
    expect(codes()).toEqual([action('01')]);
    expect(summaryValue('Resultados')).toHaveTextContent('1 entrega encontrada');
    expect(summaryValue('Busca')?.textContent).toBe('Córdoba');
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais recentes primeiro');

    const collapse = history.getByRole('button', { name: 'Recolher filtros' });
    expect(collapse).toHaveAttribute('aria-expanded', 'true');
    fireEvent.click(collapse);
    const expand = history.getByRole('button', { name: 'Expandir filtros' });
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    expect(history.queryByRole('searchbox')).not.toBeInTheDocument();
    expect(history.queryByRole('combobox')).not.toBeInTheDocument();
    expect(clearFilters).toBeVisible();
    expect(summaryValue('Busca')).toBeVisible();
    expect(periodSummary()).toBeVisible();
    expect(summaryValue('Ordenação')).toBeVisible();
    expect(summaryValue('Resultados')).toHaveTextContent('1 entrega encontrada');
    expect(codes()).toEqual([action('01')]);
    expect(exportButton).toBeEnabled();
    fireEvent.click(expand);
    expect(history.getByRole('searchbox')).toHaveValue('  Córdoba  ');
    expect(start).toHaveValue('2026-12-11');
    expect(end).toHaveValue('2026-12-11');
    expect(sort).toHaveValue('newest');

    fireEvent.change(start, { target: { value: '2026-12-12' } });
    expect(summaryValue('Resultados')).toHaveTextContent(
      'A data final deve ser igual ou posterior à data inicial.',
    );
    expect(codes()).toEqual([]);
    expect(exportButton).toBeDisabled();
    expect(history.queryByText('Período aplicado', { selector: 'dt' })).not.toBeInTheDocument();
    expect(summaryValue('Busca')).toHaveTextContent('Córdoba');
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais recentes primeiro');
    fireEvent.change(end, { target: { value: '' } });
    expect(periodSummary()).toHaveTextContent('Personalizado · A partir de 12/12/2026');
    expect(codes()).toEqual([action('03')]);
    fireEvent.click(history.getByRole('button', { name: 'Limpar período' }));
    expect(codes()).toEqual([action('03'), action('01')]);
    expect(search).toHaveValue('  Córdoba  ');
    expect(exportButton).toBeEnabled();
    expect(clearFilters).toBeEnabled();

    fireEvent.change(start, { target: { value: '2026-12-11' } });
    fireEvent.change(end, { target: { value: '2026-12-11' } });
    fireEvent.change(sort, { target: { value: 'oldest' } });
    expect(codes()).toEqual([action('01')]);
    fireEvent.click(clearFilters);
    expect(search).toHaveValue('');
    expect(start).toHaveValue('');
    expect(end).toHaveValue('');
    expect(search).toHaveFocus();
    expect(clearFilters).toBeDisabled();
    expect(sort).toHaveValue('oldest');
    expect(summaryValue('Busca')).toHaveTextContent('Sem busca');
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais antigas primeiro');
    expect(codes()).toEqual([action('01'), action('02'), action('03'), action('04')]);
    expect(summaryValue('Resultados')).toHaveTextContent('4 entregas encontradas');

    fireEvent.change(search, { target: { value: 'cordoba' } });
    vi.useFakeTimers({ toFake: ['Date'] });
    try {
      vi.setSystemTime(new Date(2027, 0, 2, 0, 15));
      const shortcuts = [
        ['Hoje', '2027-01-02', '02/01/2027', '0 entregas encontradas'],
        ['Últimos 7 dias', '2026-12-27', 'De 27/12/2026 a 02/01/2027', '0 entregas encontradas'],
        ['Últimos 30 dias', '2026-12-04', 'De 04/12/2026 a 02/01/2027', '2 entregas encontradas'],
      ] as const;
      expect(history.queryByRole('button', { pressed: true })).not.toBeInTheDocument();
      for (const [name, expectedStart, expectedDates, expectedCount] of shortcuts) {
        const shortcut = history.getByRole('button', { name });
        fireEvent.click(shortcut);
        expect(history.getByRole('button', { pressed: true })).toBe(shortcut);
        expect(start).toHaveValue(expectedStart);
        expect(end).toHaveValue('2027-01-02');
        expect(search).toHaveValue('cordoba');
        expect(sort).toHaveValue('oldest');
        expect(periodSummary()).toHaveTextContent(`${name} · ${expectedDates}`);
        expect(summaryValue('Resultados')).toHaveTextContent(expectedCount);
      }
      fireEvent.change(start, { target: { value: '2026-12-05' } });
      expect(history.queryByRole('button', { pressed: true })).not.toBeInTheDocument();
      expect(periodSummary()).toHaveTextContent('Personalizado · De 05/12/2026 a 02/01/2027');
      fireEvent.change(start, { target: { value: '2026-12-04' } });
      expect(history.getByRole('button', { pressed: true })).toHaveAccessibleName(
        'Últimos 30 dias',
      );
      fireEvent.click(history.getByRole('button', { name: 'Limpar período' }));
      expect(history.queryByRole('button', { pressed: true })).not.toBeInTheDocument();
      expect(periodSummary()).toHaveTextContent('Sem filtro de período');
    } finally {
      vi.useRealTimers();
    }

    fireEvent.change(start, { target: { value: '2026-12-11' } });
    fireEvent.change(end, { target: { value: '2026-12-11' } });
    fireEvent.click(collapse);
    fireEvent.click(clearSearch);
    expect(expand).toHaveFocus();
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    expect(summaryValue('Busca')).toHaveTextContent('Sem busca');
    expect(start).toHaveValue('2026-12-11');
    expect(end).toHaveValue('2026-12-11');
    expect(summaryValue('Resultados')).toHaveTextContent('2 entregas encontradas');
    expect(clearSearch).toBeDisabled();
    expect(clearPeriod).toBeEnabled();

    fireEvent.click(expand);
    fireEvent.change(search, { target: { value: 'cordoba' } });
    fireEvent.click(collapse);
    fireEvent.click(clearPeriod);
    expect(expand).toHaveFocus();
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    expect(summaryValue('Busca')).toHaveTextContent('cordoba');
    expect(periodSummary()).toHaveTextContent('Sem filtro de período');
    expect(summaryValue('Resultados')).toHaveTextContent('2 entregas encontradas');
    expect(clearSearch).toBeEnabled();
    expect(clearPeriod).toBeDisabled();
    expect(clearFilters).toBeEnabled();
    fireEvent.click(clearFilters);
    expect(expand).toHaveFocus();
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    expect(history.queryByRole('searchbox')).not.toBeInTheDocument();
    expect(clearFilters).toBeDisabled();
    expect(summaryValue('Busca')).toHaveTextContent('Sem busca');
    expect(periodSummary()).toHaveTextContent('Sem filtro de período');
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais antigas primeiro');
    expect(summaryValue('Resultados')).toHaveTextContent('4 entregas encontradas');
    fireEvent.click(expand);
    expect(search).toHaveValue('');
    expect(start).toHaveValue('');
    expect(end).toHaveValue('');
    expect(sort).toHaveValue('oldest');

    fireEvent.change(search, { target: { value: 'cordoba' } });
    fireEvent.change(start, { target: { value: '2026-12-11' } });
    fireEvent.change(end, { target: { value: '2026-12-12' } });
    const selectedPeriod = periodSummary()?.textContent;
    fireEvent.click(collapse);
    expect(restoreSort).toBeVisible();
    expect(restoreSort).toBeEnabled();
    expect(codes()).toEqual([action('01'), action('03')]);
    fireEvent.click(restoreSort);
    expect(restoreSort).toBeDisabled();
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    expect(expand).toHaveFocus();
    expect(summaryValue('Busca')).toHaveTextContent('cordoba');
    expect(periodSummary()?.textContent).toBe(selectedPeriod);
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais recentes primeiro');
    expect(summaryValue('Resultados')).toHaveTextContent('2 entregas encontradas');
    expect(codes()).toEqual([action('03'), action('01')]);
    fireEvent.click(expand);
    expect(search).toHaveValue('cordoba');
    expect(start).toHaveValue('2026-12-11');
    expect(end).toHaveValue('2026-12-12');
    expect(sort).toHaveValue('newest');

    fireEvent.change(sort, { target: { value: 'oldest' } });
    fireEvent.click(collapse);
    expect(restoreDefaults).toBeVisible();
    fireEvent.click(restoreDefaults);
    const undo = history.getByRole('button', { name: 'Desfazer' });
    expect(undo).toHaveFocus();
    expect(restoreDefaults).toBeDisabled();
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    expect(summaryValue('Busca')).toHaveTextContent('Sem busca');
    expect(periodSummary()).toHaveTextContent('Sem filtro de período');
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais recentes primeiro');
    expect(summaryValue('Resultados')).toHaveTextContent('4 entregas encontradas');
    expect(codes()).toEqual([action('03'), action('02'), action('01'), action('04')]);
    fireEvent.click(expand);
    expect(search).toHaveValue('');
    expect(start).toHaveValue('');
    expect(end).toHaveValue('');
    expect(sort).toHaveValue('newest');

    fireEvent.click(collapse);
    fireEvent.click(undo);
    expect(history.queryByRole('button', { name: 'Desfazer' })).not.toBeInTheDocument();
    expect(history.getByRole('button', { name: 'Refazer' })).toHaveFocus();
    expect(expand).toHaveAttribute('aria-expanded', 'false');
    expect(summaryValue('Busca')).toHaveTextContent('cordoba');
    expect(periodSummary()?.textContent).toBe(selectedPeriod);
    expect(summaryValue('Ordenação')).toHaveTextContent('Mais antigas primeiro');
    expect(codes()).toEqual([action('01'), action('03')]);

    fireEvent.click(expand);
    expect(search).toHaveValue('cordoba');
    expect(start).toHaveValue('2026-12-11');
    expect(end).toHaveValue('2026-12-12');
    expect(sort).toHaveValue('oldest');
    fireEvent.change(search, { target: { value: 'bilbao' } });
    expect(history.queryByRole('button', { name: 'Refazer' })).not.toBeInTheDocument();
    fireEvent.click(restoreDefaults);
    expect(history.getByRole('button', { name: 'Desfazer' })).toBeVisible();
    fireEvent.change(search, { target: { value: 'cordoba' } });
    expect(history.queryByRole('button', { name: 'Desfazer' })).not.toBeInTheDocument();
    expect(fetch).toHaveBeenCalledTimes(2);
  });

  it('withholds mismatched or unavailable delivery details and lets the visitor try again', async () => {
    vi.stubGlobal(
      'fetch',
      vi
        .fn()
        .mockResolvedValueOnce(json(200))
        .mockResolvedValueOnce(json(200, workspace))
        .mockResolvedValueOnce(
          json(200, { workspaceId: 'other', delivery, stops: ['Madrid', 'Tarancón', 'Valencia'] }),
        )
        .mockResolvedValueOnce(json(404, { error: 'demo_delivery_not_found' }))
        .mockResolvedValueOnce(new Response(null, { status: 401 })),
    );
    render(<DemoSessionPanel language="pt" />);
    fireEvent.click(await screen.findByRole('button', { name: /WJ-00000000-01/ }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Não foi possível abrir a rota');
    expect(screen.queryByText('Tarancón')).not.toBeInTheDocument();
    const retry = () => screen.findByRole('button', { name: 'Tentar novamente' });
    fireEvent.click(await retry());
    fireEvent.click(await retry());
    expect(await screen.findByRole('button', { name: 'Iniciar demonstração' })).toBeEnabled();
    expect(screen.queryByRole('heading', { name: 'Rota simulada' })).not.toBeInTheDocument();
  });

  it.each([null, {}, { ...session, expiresAt: 'invalid' }])(
    'rejects invalid session metadata (%j)',
    async (body) => {
      vi.stubGlobal('fetch', vi.fn().mockResolvedValueOnce(json(200, body)));
      await expect(requestDemoSession('GET')).rejects.toThrow('Invalid demo session response');
    },
  );
});
