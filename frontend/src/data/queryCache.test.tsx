import React from 'react';
import { act, render, renderHook, screen, waitFor } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, queries, useData } from '../api';
import { createQueryCache, REFRESH_INTERVAL_MS } from './queryCache';

/** Servidor simulado: cuenta los GET por ruta y responde a CSRF y escrituras. */
function server() {
  const reads = new Map<string, number>();
  vi.mocked(fetch).mockImplementation(async (input, init) => {
    const url = String(input).replace('/api/v1', '');
    if (url === '/auth/csrf') return Response.json({ token: 't', headerName: 'X-CSRF' });
    if ((init?.method ?? 'GET') !== 'GET') return new Response('');
    reads.set(url, (reads.get(url) ?? 0) + 1);
    return Response.json({ path: url, read: reads.get(url) });
  });
  return { reads: (path: string) => reads.get(path) ?? 0 };
}

function Reader({ path, label }: Readonly<{ path: string; label: string }>) {
  const { data, loading } = useData<{ read?: number }>(path, {});
  return <p>{label}: {loading ? 'cargando' : `lectura ${data.read}`}</p>;
}

beforeEach(() => {
  vi.stubGlobal('fetch', vi.fn());
  queries.clear();
});

afterEach(() => {
  vi.useRealTimers();
});

describe('lecturas compartidas', () => {
  it('dos componentes con la misma ruta comparten una sola petición', async () => {
    const { reads } = server();
    render(<><Reader path="/notifications" label="Encabezado"/><Reader path="/notifications" label="Inicio"/></>);
    expect(await screen.findByText('Encabezado: lectura 1')).toBeInTheDocument();
    expect(screen.getByText('Inicio: lectura 1')).toBeInTheDocument();
    expect(reads('/notifications')).toBe(1);
  });

  it('dos cargas concurrentes de la misma ruta comparten la petición en vuelo', async () => {
    const fetcher = vi.fn(async () => 'ok');
    const cache = createQueryCache(fetcher);
    await Promise.all([cache.load('/notifications'), cache.load('/notifications')]);
    expect(fetcher).toHaveBeenCalledTimes(1);
  });

  it('en StrictMode, montar dos lectores de la misma ruta hace una sola petición', async () => {
    const { reads } = server();
    render(<React.StrictMode><Reader path="/notifications" label="Encabezado"/><Reader path="/notifications" label="Inicio"/></React.StrictMode>);
    expect(await screen.findByText('Inicio: lectura 1')).toBeInTheDocument();
    expect(reads('/notifications')).toBe(1);
  });

  it('una escritura relee lo afectado y no recarga consultas ajenas', async () => {
    const { reads } = server();
    render(<>
      <Reader path="/notifications" label="Avisos"/>
      <Reader path="/reports?month=2026-12" label="Reporte"/>
      <Reader path="/callouts/otra" label="Otra convocatoria"/>
    </>);
    await screen.findByText('Avisos: lectura 1');
    await screen.findByText('Reporte: lectura 1');
    await screen.findByText('Otra convocatoria: lectura 1');

    await act(async () => { await api('/notifications/n1/read', 'POST'); });

    expect(await screen.findByText('Avisos: lectura 2')).toBeInTheDocument();
    expect(reads('/reports?month=2026-12')).toBe(1);
    expect(reads('/callouts/otra')).toBe(1);
  });

  it('inscribirse relee la convocatoria, el listado y la agenda, pero no otra convocatoria', async () => {
    const { reads } = server();
    render(<>
      <Reader path="/callouts/c1" label="Detalle"/>
      <Reader path="/callouts?history=false" label="Listado"/>
      <Reader path="/enrollments" label="Mis inscripciones"/>
      <Reader path="/callouts/c2" label="Otra"/>
      <Reader path="/attendance/hours" label="Horas"/>
    </>);
    await screen.findByText('Horas: lectura 1');

    await act(async () => { await api('/callouts/c1/enrollments', 'POST', { position: 'SOCORRISTA' }); });

    await screen.findByText('Detalle: lectura 2');
    await screen.findByText('Listado: lectura 2');
    await screen.findByText('Mis inscripciones: lectura 2');
    expect(reads('/callouts/c2')).toBe(1);
    expect(reads('/attendance/hours')).toBe(1);
  });

  it('conserva los datos durante un refresco: no hay recarga visible', async () => {
    server();
    render(<Reader path="/notifications" label="Avisos"/>);
    await screen.findByText('Avisos: lectura 1');
    let release!: () => void;
    vi.mocked(fetch).mockImplementationOnce(() => new Promise(resolve => { release = () => resolve(Response.json({ read: 2 })); }));
    act(() => queries.invalidate(path => path === '/notifications'));
    expect(screen.getByText('Avisos: lectura 1')).toBeInTheDocument();
    await act(async () => release());
    expect(await screen.findByText('Avisos: lectura 2')).toBeInTheDocument();
  });

  it('descarta la respuesta en vuelo que una escritura dejó desactualizada', async () => {
    let releaseOld!: () => void;
    vi.mocked(fetch)
      .mockImplementationOnce(() => new Promise(resolve => { releaseOld = () => resolve(Response.json(['antes'])); }))
      .mockResolvedValueOnce(Response.json(['después']));
    const { result } = renderHook(() => useData<string[]>('/notifications', []));
    act(() => queries.invalidate(path => path === '/notifications'));
    await waitFor(() => expect(result.current.data).toEqual(['después']));
    await act(async () => releaseOld());
    expect(result.current.data).toEqual(['después']);
  });

  it('una ruta invalidada sin componentes montados se vuelve a pedir al montarse', async () => {
    const { reads } = server();
    const first = render(<Reader path="/schedule?date=2026-12-07" label="Agenda"/>);
    await screen.findByText('Agenda: lectura 1');
    first.unmount();
    act(() => queries.invalidate(path => path.startsWith('/schedule')));
    expect(reads('/schedule?date=2026-12-07')).toBe(1);
    render(<Reader path="/schedule?date=2026-12-07" label="Agenda"/>);
    expect(screen.getByText('Agenda: cargando')).toBeInTheDocument();
    expect(await screen.findByText('Agenda: lectura 2')).toBeInTheDocument();
  });
});

describe('refresco periódico', () => {
  it('usa un temporizador por ruta, no uno por componente', async () => {
    vi.useFakeTimers();
    const fetcher = vi.fn(async () => 'ok');
    const cache = createQueryCache(fetcher);
    const stop = subscribeTwice(cache);
    await vi.advanceTimersByTimeAsync(0);
    expect(fetcher).toHaveBeenCalledTimes(1);
    await vi.advanceTimersByTimeAsync(REFRESH_INTERVAL_MS);
    expect(fetcher).toHaveBeenCalledTimes(2);
    stop();
    await vi.advanceTimersByTimeAsync(REFRESH_INTERVAL_MS);
    expect(fetcher).toHaveBeenCalledTimes(2);
  });

  it('no refresca con la pestaña oculta', async () => {
    vi.useFakeTimers();
    const fetcher = vi.fn(async () => 'ok');
    const cache = createQueryCache(fetcher);
    const hidden = vi.spyOn(document, 'visibilityState', 'get').mockReturnValue('hidden');
    try {
      const stop = subscribeTwice(cache);
      await vi.advanceTimersByTimeAsync(REFRESH_INTERVAL_MS * 3);
      expect(fetcher).toHaveBeenCalledTimes(1);
      stop();
    } finally {
      hidden.mockRestore();
    }
  });
});

/** Dos suscriptores a la misma ruta, como dos componentes montados. */
function subscribeTwice(cache: ReturnType<typeof createQueryCache>) {
  const first = renderHook(() => cache.useQuery('/notifications'));
  const second = renderHook(() => cache.useQuery('/notifications'));
  return () => { first.unmount(); second.unmount(); };
}
