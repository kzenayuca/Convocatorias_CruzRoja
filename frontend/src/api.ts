import { affectedBy } from './data/invalidation';
import { createQueryCache } from './data/queryCache';

export type Row = Record<string, any>;
export type Session = { id: string; name: string; email: string; role: string; graduated: boolean };
export type LoginResponse = { accessToken: string; tokenType: 'Bearer'; expiresIn: number; user: Session };
// Solo memoria: no se persisten credenciales en localStorage, cookies ni URLs.
let accessToken: string | undefined;

export function clearAuthentication() {
  accessToken = undefined;
  queries.reset();
}

/** Punto único también para PDFs, fotos y evidencias privadas. */
export async function apiFetch(path: string, init: RequestInit = {}): Promise<Response> {
  if (!path.startsWith('/') || path.startsWith('//')) throw new Error('Ruta de API inválida.');
  const headers = new Headers(init.headers);
  const publicRequest = path === '/auth/login' || path === '/auth/register';
  const sentToken = publicRequest ? undefined : accessToken;
  if (sentToken) headers.set('Authorization', `Bearer ${sentToken}`);
  const response = await fetch(`/api/v1${path}`, { ...init, headers, credentials: 'omit' });
  if (!response.ok) {
    const data = await response.json().catch(() => ({}));
    if (response.status === 401 && !publicRequest && sentToken === accessToken) {
      clearAuthentication();
      globalThis.dispatchEvent(new Event('session-expired'));
    }
    throw new Error(data.mensaje || (response.status === 403 ? 'No tienes permiso para esta operación.' : 'No se pudo completar la operación.'));
  }
  return response;
}

export async function api<T = any>(path: string, method = 'GET', body?: unknown): Promise<T> {
  const headers: Record<string, string> = {};
  if (body !== undefined && !(body instanceof FormData)) headers['Content-Type'] = 'application/json';
  let requestBody: BodyInit | undefined;
  if (body instanceof FormData) requestBody = body;
  else if (body !== undefined) requestBody = JSON.stringify(body);
  const response = await apiFetch(path, { method, headers, body: requestBody });
  const text = await response.text();
  const result = text ? JSON.parse(text) : undefined;
  if (path === '/auth/login') {
    const login = result as LoginResponse;
    if (!login.accessToken || login.tokenType !== 'Bearer' || !login.user) throw new Error('Respuesta de autenticación inválida.');
    clearAuthentication();
    accessToken = login.accessToken;
  }
  if (path === '/auth/logout') clearAuthentication();
  // Cada escritura exitosa invalida solo las lecturas que afecta (ver data/invalidation.ts).
  if (method !== 'GET') queries.invalidate(affectedBy(method, path));
  return result as T;
}

/** Lecturas compartidas: una petición por ruta aunque varios componentes la usen. */
export const queries = createQueryCache(path => api(path));

/**
 * Lee una ruta desde la caché compartida. `loading` solo es verdadero mientras no hay datos de esa
 * ruta: los refrescos posteriores conservan lo mostrado y no producen recargas visibles.
 */
export function useData<T>(path: string, initial: T) {
  const state = queries.useQuery(path);
  return { data: state.hasData ? state.data as T : initial, error: state.error, loading: state.fetching && !state.hasData };
}

export const date = (value: string | null | undefined) => value ? new Date(value).toLocaleString('es-PE', { timeZone: 'America/Lima' }) : '—';
export const delay = (minutes: number) => { const seconds = Math.round(Number(minutes) * 60); return `${Math.floor(seconds / 60)} min ${seconds % 60} s`; };
export const monthNow = () => new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Lima', year: 'numeric', month: '2-digit' }).format(new Date());
export function localInput(value: string | null | undefined) {
  if (!value) return '';
  return new Intl.DateTimeFormat('sv-SE', { timeZone: 'America/Lima', year: 'numeric', month: '2-digit', day: '2-digit', hour: '2-digit', minute: '2-digit', hourCycle: 'h23' }).format(new Date(value)).replace(' ', 'T');
}
export const manager = (user: Session) => user.role === 'JEFATURA';
