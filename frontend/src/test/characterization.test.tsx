import React from 'react';
import { act, fireEvent, render, renderHook, screen, waitFor } from '@testing-library/react';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { Action, DataForm, PdfDownload, SaveFeedback, saveSucceeded } from '../components';
import { api, queries, useData } from '../api';

beforeEach(() => {
  vi.stubGlobal('fetch', vi.fn());
  queries.clear();
});

describe('useData: comportamiento previo a la refactorización', () => {
  it('carga datos y termina el indicador de carga', async () => {
    vi.mocked(fetch).mockResolvedValue(Response.json([{ id: '1' }]));
    const { result } = renderHook(() => useData('/items', []));
    expect(result.current.loading).toBe(true);
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.data).toEqual([{ id: '1' }]);
    expect(result.current.error).toBe('');
  });

  it('muestra errores sin dejar la carga activa', async () => {
    vi.mocked(fetch).mockRejectedValue(new Error('Sin conexión'));
    const { result } = renderHook(() => useData('/items', []));
    await waitFor(() => expect(result.current.loading).toBe(false));
    expect(result.current.error).toBe('Sin conexión');
  });

  it('relee la ruta cuando una escritura la afecta', async () => {
    vi.mocked(fetch).mockImplementation(async input =>
      String(input).endsWith('/auth/csrf') ? Response.json({ token: 't', headerName: 'X-CSRF' }) : Response.json([]));
    renderHook(() => useData('/notifications', []));
    await waitFor(() => expect(fetch).toHaveBeenCalledTimes(1));
    await act(async () => { await api('/notifications/1/read', 'POST'); });
    await waitFor(() => expect(vi.mocked(fetch).mock.calls.filter(([url]) => url === '/api/v1/notifications')).toHaveLength(2));
  });

  it('ignora la respuesta anterior al cambiar de ruta', async () => {
    let resolveOld!: (value: Response) => void;
    vi.mocked(fetch)
      .mockImplementationOnce(
        () =>
          new Promise((resolve) => {
            resolveOld = resolve;
          }),
      )
      .mockResolvedValueOnce(Response.json(['nuevo']));
    const { result, rerender } = renderHook(({ path }) => useData(path, []), {
      initialProps: { path: '/old' },
    });
    rerender({ path: '/new' });
    await waitFor(() => expect(result.current.data).toEqual(['nuevo']));
    await act(async () => resolveOld(Response.json(['viejo'])));
    expect(result.current.data).toEqual(['nuevo']);
  });
});

describe('formularios y acciones compartidos', () => {
  it('publica y permite cerrar el aviso de un guardado exitoso', () => {
    render(<SaveFeedback />);
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
    act(() => saveSucceeded(document.body, 'Cambios guardados'));
    expect(screen.getByRole('status')).toHaveTextContent('Cambios guardados');
    fireEvent.click(screen.getByRole('button', { name: 'Cerrar aviso de guardado' }));
    expect(screen.queryByRole('status')).not.toBeInTheDocument();
  });

  it('muestra el error del servidor si el PDF no se puede descargar', async () => {
    vi.mocked(fetch).mockResolvedValue(Response.json({ mensaje: 'Reporte aún no publicado' }, { status: 403 }));
    render(<PdfDownload path="/reports/pdf" filename="reporte.pdf" />);
    fireEvent.click(screen.getByRole('button', { name: /descargar pdf/i }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Reporte aún no publicado');
    expect(screen.getByRole('button', { name: /descargar pdf/i })).toBeEnabled();
  });

  it('notifica cuando el servidor devuelve una sesión expirada', async () => {
    vi.mocked(fetch).mockResolvedValue(Response.json({ mensaje: 'Sesión expirada' }, { status: 401 }));
    const expired = vi.fn();
    globalThis.addEventListener('session-expired', expired);
    try {
      await expect(api('/profile')).rejects.toThrow('Sesión expirada');
      expect(expired).toHaveBeenCalledOnce();
    } finally {
      globalThis.removeEventListener('session-expired', expired);
    }
  });

  it('convierte números, avisa y cierra details solo después del éxito', async () => {
    const submit = vi.fn().mockResolvedValue(undefined);
    const changed = vi.fn();
    window.addEventListener('data-changed', changed);
    try {
      render(
        <details open>
          <summary>Editar</summary>
          <DataForm fields={[{ name: 'hours', label: 'Horas', type: 'number' }]} submit={submit} />
        </details>,
      );
      fireEvent.change(screen.getByLabelText('Horas'), { target: { value: '2' } });
      fireEvent.click(screen.getByRole('button', { name: 'Guardar' }));
      await waitFor(() => expect(submit).toHaveBeenCalledWith({ hours: 2 }));
      expect(await screen.findByRole('status')).toHaveTextContent('Guardado correctamente.');
      expect(screen.getByText('Editar').closest('details')).not.toHaveAttribute('open');
      // La invalidación la hace api() por recurso; el formulario ya no emite el evento global.
      expect(changed).not.toHaveBeenCalled();
    } finally {
      window.removeEventListener('data-changed', changed);
    }
  });

  it('conserva los valores y permite reintentar al fallar', async () => {
    const submit = vi
      .fn()
      .mockRejectedValueOnce(new Error('No guardado'))
      .mockResolvedValueOnce(undefined);
    render(<DataForm fields={[{ name: 'name', label: 'Nombre' }]} submit={submit} />);
    fireEvent.change(screen.getByLabelText('Nombre'), { target: { value: 'Lizeth' } });
    fireEvent.click(screen.getByRole('button', { name: 'Guardar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('No guardado');
    expect(screen.getByLabelText('Nombre')).toHaveValue('Lizeth');
    fireEvent.click(screen.getByRole('button', { name: 'Guardar' }));
    expect(await screen.findByRole('status')).toHaveTextContent('Guardado correctamente.');
  });

  it('Action muestra fallos y vuelve a habilitar el botón', async () => {
    vi.mocked(fetch).mockRejectedValue(new Error('Sin conexión'));
    render(<Action path="/items/1">Enviar</Action>);
    fireEvent.click(screen.getByRole('button', { name: 'Enviar' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Sin conexión');
    expect(screen.getByRole('button', { name: 'Enviar' })).toBeEnabled();
  });
});
