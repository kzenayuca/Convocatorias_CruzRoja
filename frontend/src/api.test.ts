import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { api, apiFetch, clearAuthentication, queries } from './api';

const user = { id: 'u1', name: 'Ana', email: 'ana@demo.pe', role: 'VOLUNTARIO', graduated: false };
const login = { accessToken: 'signed.jwt.token', tokenType: 'Bearer', expiresIn: 900, user };

beforeEach(() => {
  vi.stubGlobal('fetch', vi.fn());
  clearAuthentication();
});
afterEach(() => { clearAuthentication(); vi.unstubAllGlobals(); });

async function authenticate() {
  vi.mocked(fetch).mockResolvedValueOnce(Response.json(login));
  return api('/auth/login', 'POST', { email: user.email, password: 'demo' });
}

describe('autenticación JWT de la API', () => {
  it('inicia sesión sin CSRF ni cookies y guarda el token solo en memoria', async () => {
    expect(await authenticate()).toEqual(login);
    expect(fetch).toHaveBeenCalledTimes(1);
    const [url, init] = vi.mocked(fetch).mock.calls[0];
    expect(url).toBe('/api/v1/auth/login');
    expect(init?.credentials).toBe('omit');
    expect(new Headers(init?.headers).has('Authorization')).toBe(false);
    expect(localStorage.length).toBe(0);
    expect(sessionStorage.length).toBe(0);
    vi.mocked(fetch).mockResolvedValueOnce(Response.json(user));
    await api('/auth/me');
    const headers = new Headers(vi.mocked(fetch).mock.calls[1][1]?.headers);
    expect(headers.get('Authorization')).toBe('Bearer signed.jwt.token');
  });

  it('adjunta Bearer también a escrituras y archivos binarios sin token en URL', async () => {
    await authenticate();
    vi.mocked(fetch).mockResolvedValueOnce(new Response(null));
    await api('/profile/phone', 'PUT', { phone: '987654321' });
    vi.mocked(fetch).mockResolvedValueOnce(new Response('pdf'));
    await apiFetch('/reports/pdf');
    for (const [url, init] of vi.mocked(fetch).mock.calls.slice(1)) {
      expect(new Headers(init?.headers).get('Authorization')).toBe('Bearer signed.jwt.token');
      expect(String(url)).not.toContain(login.accessToken);
      expect(init?.credentials).toBe('omit');
    }
  });

  it('descarta el token y la caché al recibir 401', async () => {
    await authenticate();
    const clear = vi.spyOn(queries, 'reset');
    const expired = vi.fn();
    globalThis.addEventListener('session-expired', expired);
    try {
      vi.mocked(fetch).mockResolvedValueOnce(Response.json({ mensaje: 'Token expirado' }, { status: 401 }));
      await expect(api('/profile')).rejects.toThrow('Token expirado');
      expect(clear).toHaveBeenCalled();
      expect(expired).toHaveBeenCalledOnce();
      vi.mocked(fetch).mockResolvedValueOnce(Response.json({}));
      await api('/profile');
      expect(new Headers(vi.mocked(fetch).mock.lastCall?.[1]?.headers).has('Authorization')).toBe(false);
    } finally { globalThis.removeEventListener('session-expired', expired); clear.mockRestore(); }
  });

  it('mantiene la autenticación cuando solo falta un permiso (403)', async () => {
    await authenticate();
    vi.mocked(fetch).mockResolvedValueOnce(Response.json({ mensaje: 'Solo jefatura' }, { status: 403 }));
    await expect(api('/users')).rejects.toThrow('Solo jefatura');
    vi.mocked(fetch).mockResolvedValueOnce(Response.json(user));
    await api('/auth/me');
    expect(new Headers(vi.mocked(fetch).mock.lastCall?.[1]?.headers).get('Authorization')).toBe('Bearer signed.jwt.token');
  });

  it('al salir elimina el token y no lo envía en logins posteriores', async () => {
    await authenticate();
    vi.mocked(fetch).mockResolvedValueOnce(Response.json({ mensaje: 'Elimine el token' }));
    await api('/auth/logout', 'POST');
    vi.mocked(fetch).mockResolvedValueOnce(Response.json(user));
    await api('/auth/me');
    expect(new Headers(vi.mocked(fetch).mock.lastCall?.[1]?.headers).has('Authorization')).toBe(false);
    await authenticate();
    expect(new Headers(vi.mocked(fetch).mock.lastCall?.[1]?.headers).has('Authorization')).toBe(false);
  });

  it('no autentica ante credenciales incorrectas', async () => {
    vi.mocked(fetch).mockResolvedValueOnce(Response.json({ mensaje: 'Credenciales incorrectas' }, { status: 401 }));
    await expect(api('/auth/login', 'POST', {})).rejects.toThrow('Credenciales incorrectas');
    vi.mocked(fetch).mockResolvedValueOnce(Response.json({}));
    await api('/auth/me');
    expect(new Headers(vi.mocked(fetch).mock.lastCall?.[1]?.headers).has('Authorization')).toBe(false);
  });

  it('no permite enviar las credenciales a una URL externa', async () => {
    await authenticate();
    await expect(apiFetch('//example.com/private')).rejects.toThrow('Ruta de API inválida');
    await expect(apiFetch('https://example.com/private')).rejects.toThrow('Ruta de API inválida');
    expect(fetch).toHaveBeenCalledTimes(1);
  });
});
