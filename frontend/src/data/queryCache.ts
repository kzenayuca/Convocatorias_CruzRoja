import { useCallback, useSyncExternalStore } from 'react';

/** Estado de una lectura compartida por todos los componentes que usan la misma ruta. */
export type QuerySnapshot = { data: unknown; hasData: boolean; error: string; fetching: boolean };
export type QueryMatcher = (path: string) => boolean;

type Entry = {
  snapshot: QuerySnapshot;
  listeners: Set<() => void>;
  inflight?: Promise<void>;
  generation: number;
  stale: boolean;
  timer?: ReturnType<typeof setInterval>;
};

export const REFRESH_INTERVAL_MS = 60_000;
const NOT_LOADED: QuerySnapshot = { data: undefined, hasData: false, error: '', fetching: true };

/**
 * Caché de lecturas por ruta: comparte la petición en vuelo, refresca cada ruta montada con un
 * solo temporizador y vuelve a leer solo las rutas que una escritura invalida.
 */
export function createQueryCache(fetcher: (path: string) => Promise<unknown>, intervalMs = REFRESH_INTERVAL_MS) {
  const entries = new Map<string, Entry>();

  function entryOf(path: string): Entry {
    let entry = entries.get(path);
    if (!entry) {
      entry = { snapshot: NOT_LOADED, listeners: new Set(), generation: 0, stale: true };
      entries.set(path, entry);
    }
    return entry;
  }

  function publish(entry: Entry, patch: Partial<QuerySnapshot>) {
    entry.snapshot = { ...entry.snapshot, ...patch };
    entry.listeners.forEach(listener => listener());
  }

  function load(path: string): Promise<void> {
    const entry = entryOf(path);
    if (entry.inflight) return entry.inflight;
    const generation = entry.generation;
    if (!entry.snapshot.fetching) publish(entry, { fetching: true });
    const run: Promise<void> = fetcher(path)
      .then(
        data => {
          if (generation !== entry.generation) return;
          entry.stale = false;
          publish(entry, { data, hasData: true, error: '', fetching: false });
        },
        (error: unknown) => {
          if (generation !== entry.generation) return;
          publish(entry, { error: (error as Error).message, fetching: false });
        },
      )
      .finally(() => { if (entry.inflight === run) entry.inflight = undefined; });
    entry.inflight = run;
    return run;
  }

  function subscribe(path: string, listener: () => void) {
    const entry = entryOf(path);
    entry.listeners.add(listener);
    if (entry.listeners.size === 1) {
      entry.timer = globalThis.setInterval(() => {
        if (globalThis.document?.visibilityState !== 'hidden') void load(path);
      }, intervalMs);
      if (entry.stale) void load(path);
    }
    return () => {
      entry.listeners.delete(listener);
      if (entry.listeners.size === 0) {
        globalThis.clearInterval(entry.timer);
        entry.timer = undefined;
        entry.stale = true;
      }
    };
  }

  /** Descarta respuestas en vuelo de las rutas afectadas y relee solo las que están montadas. */
  function invalidate(matches: QueryMatcher) {
    for (const [path, entry] of entries) {
      if (!matches(path)) continue;
      entry.generation++;
      entry.inflight = undefined;
      entry.stale = true;
      if (entry.listeners.size > 0) void load(path);
      else entries.delete(path);
    }
  }

  function snapshot(path: string): QuerySnapshot {
    return entries.get(path)?.snapshot ?? NOT_LOADED;
  }

  function useQuery(path: string): QuerySnapshot {
    const subscribeToPath = useCallback((listener: () => void) => subscribe(path, listener), [path]);
    const read = useCallback(() => snapshot(path), [path]);
    return useSyncExternalStore(subscribeToPath, read, read);
  }

  /** Cambio de identidad: borra datos privados sin relanzar peticiones del usuario anterior. */
  function reset() {
    for (const [path, entry] of entries) {
      entry.generation++;
      entry.inflight = undefined;
      entry.stale = true;
      if (entry.listeners.size === 0) entries.delete(path);
      else publish(entry, { data: undefined, hasData: false, error: '', fetching: false });
    }
  }

  return { useQuery, invalidate, clear: () => invalidate(() => true), reset, load, snapshot };
}
