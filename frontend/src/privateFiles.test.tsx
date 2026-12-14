import React from 'react';
import { fireEvent, render, screen, waitFor } from '@testing-library/react';
import { beforeEach, expect, it, vi } from 'vitest';
import { api, clearAuthentication } from './api';
import { PdfDownload, PrivateDownload, PrivateImage } from './components';

const createObjectURL = vi.fn(() => 'blob:private-file');
const revokeObjectURL = vi.fn();

beforeEach(async () => {
  clearAuthentication();
  vi.stubGlobal('fetch', vi.fn());
  createObjectURL.mockClear();
  revokeObjectURL.mockClear();
  vi.stubGlobal('URL', { createObjectURL, revokeObjectURL });
  vi.mocked(fetch).mockResolvedValueOnce(Response.json({
    accessToken: 'private.jwt', tokenType: 'Bearer', expiresIn: 900,
    user: { id: '1', name: 'Ana', email: 'ana@demo.pe', role: 'VOLUNTARIO', graduated: false },
  }));
  await api('/auth/login', 'POST', {});
});

it('solicita una foto con Bearer, muestra un Blob y libera la URL al desmontar', async () => {
  vi.mocked(fetch).mockResolvedValueOnce(new Response('image', { headers: { 'Content-Type': 'image/png' } }));
  const view = render(<PrivateImage path="/callouts/1/photo" alt="Equipo"/>);
  expect(await screen.findByRole('img', { name: 'Equipo' })).toHaveAttribute('src', 'blob:private-file');
  const [url, init] = vi.mocked(fetch).mock.lastCall!;
  expect(url).toBe('/api/v1/callouts/1/photo');
  expect(new Headers(init?.headers).get('Authorization')).toBe('Bearer private.jwt');
  view.unmount();
  expect(revokeObjectURL).toHaveBeenCalledWith('blob:private-file');
});

it('no crea una URL Blob si la foto privada devuelve 403', async () => {
  vi.mocked(fetch).mockResolvedValueOnce(Response.json({ mensaje: 'Solo participantes' }, { status: 403 }));
  render(<PrivateImage path="/callouts/1/photo" alt="Equipo"/>);
  expect(await screen.findByRole('alert')).toHaveTextContent('Solo participantes');
  expect(screen.queryByRole('img')).not.toBeInTheDocument();
  expect(createObjectURL).not.toHaveBeenCalled();
});

it('descarga PDFs usando Bearer sin abrir directamente una ruta protegida', async () => {
  vi.mocked(fetch).mockResolvedValueOnce(new Response('pdf'));
  const click = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
  try {
    render(<PdfDownload path="/reports/pdf" filename="reporte.pdf"/>);
    fireEvent.click(screen.getByRole('button', { name: /Descargar PDF/ }));
    await waitFor(() => expect(click).toHaveBeenCalledOnce());
    expect(new Headers(vi.mocked(fetch).mock.lastCall?.[1]?.headers).get('Authorization')).toBe('Bearer private.jwt');
    expect(createObjectURL).toHaveBeenCalledOnce();
  } finally { click.mockRestore(); }
});

it('una evidencia rechazada muestra el error sin iniciar descarga', async () => {
  vi.mocked(fetch).mockResolvedValueOnce(Response.json({ mensaje: 'Solo jefatura' }, { status: 403 }));
  render(<PrivateDownload path="/justifications/1/evidence" filename="evidencia" label="Ver evidencia privada →"/>);
  fireEvent.click(screen.getByRole('button', { name: /Ver evidencia/ }));
  expect(await screen.findByRole('alert')).toHaveTextContent('Solo jefatura');
  expect(createObjectURL).not.toHaveBeenCalled();
});
