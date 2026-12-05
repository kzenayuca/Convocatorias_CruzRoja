import React from 'react';
import { fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { beforeEach, expect, it, vi } from 'vitest';
import { JustificationsPage, NotificationsPage, ReportsPage, ServicesPage } from './ActivityPages';
import { monthNow } from './api';

const volunteer = { id: 'v1', name: 'Ana', email: 'ana@example.org', role: 'VOLUNTARIO', graduated: false };
const chief = { ...volunteer, role: 'JEFATURA' };

beforeEach(() => {
  vi.stubGlobal('fetch', vi.fn());
  HTMLElement.prototype.scrollIntoView = vi.fn();
});

function respond(routes: Record<string, unknown>) {
  vi.mocked(fetch).mockImplementation(async input => {
    const path = String(input).replace('/api/v1', '');
    if (!Object.hasOwn(routes, path)) throw new Error(`Ruta inesperada: ${path}`);
    return Response.json(routes[path]);
  });
}

it('distingue solicitudes pendientes, vigentes y fuera de plazo en Mis servicios', async () => {
  const future = (hours: number) => new Date(Date.now() + hours * 3_600_000).toISOString();
  const enrollment = { kind: 'SERVICIO', status: 'CONFIRMADA', position: 'VOLUNTARIO', end_at: future(80) };
  const year = Number(monthNow().slice(0, 4));
  respond({
    '/enrollments': [
      { ...enrollment, id: 'pending', title: 'Servicio pendiente', start_at: future(72), cancellation_requested_at: future(-1), cancellation_reason: 'Viaje' },
      { ...enrollment, id: 'available', title: 'Servicio disponible', start_at: future(72) },
      { ...enrollment, id: 'expired', title: 'Servicio próximo', start_at: future(24) },
    ],
    '/attendance': [],
    [`/attendance/hours?month=${monthNow()}`]: {},
    [`/attendance/year?year=${year}`]: { year, hours: 18, months: [] },
    '/attendance/progress': {
      condition: 'FORMACION', eligible_for_graduation: true, progress: { balance: 18, required: 16, remaining: 0 },
    },
    '/attendance-reviews/rev1': { id: 'rev1', title: 'Turno de prueba', status: 'PENDIENTE', reason: 'Marcación incompleta' },
  });

  render(<MemoryRouter initialEntries={['/services?review=rev1']}><ServicesPage/></MemoryRouter>);
  (await screen.findByText(/Servicio pendiente/)).closest('details')!.open = true;
  expect(await screen.findByText('Solicitud pendiente de gestión: Viaje')).toBeVisible();
  screen.getByText(/Servicio disponible/).closest('details')!.open = true;
  screen.getByText('Solicitar cancelación con reemplazo').closest('details')!.open = true;
  expect(screen.getByRole('button', { name: 'Solicitar reemplazo a Jefatura' })).toBeVisible();
  screen.getByText(/Servicio próximo/).closest('details')!.open = true;
  expect(screen.getByText('El plazo para solicitar un reemplazo terminó.')).toBeVisible();
  expect(screen.getByText(/Mi saldo anual · Saldo anual: 18 h/)).toBeInTheDocument();
  expect(screen.getByText(/Meta de formación alcanzada/)).toBeVisible();
  expect(screen.getByText('Marcación incompleta')).toBeVisible();
});

it('filtra las justificaciones de Jefatura y muestra el detalle enlazado', async () => {
  const pending = { id: 'j1', kind: 'ASISTENCIA', status: 'PENDIENTE', title: 'Primera guardia', name: 'Ana', reason: 'Error de control' };
  const approved = { ...pending, id: 'j2', status: 'APROBADA', title: 'Segunda guardia' };
  respond({ '/justifications': [pending, approved], '/justifications/j2': approved });

  const { unmount } = render(<MemoryRouter><JustificationsPage user={chief}/></MemoryRouter>);
  expect(await screen.findByText(/Primera guardia/)).toBeVisible();
  expect(screen.queryByText(/Segunda guardia/)).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('button', { name: /APROBADA · 1/ }));
  expect(screen.getByText(/Segunda guardia/)).toBeVisible();
  fireEvent.change(screen.getByRole('textbox', { name: 'Buscar justificaciones' }), { target: { value: 'sin coincidencias' } });
  expect(screen.getByText(/No hay justificaciones/)).toBeVisible();
  unmount();

  render(<MemoryRouter initialEntries={['/justifications?request=j2']}><JustificationsPage user={volunteer}/></MemoryRouter>);
  expect(await screen.findByText('Error de control')).toBeVisible();
  expect(screen.queryByText('Revisar decisión (queda auditado)')).not.toBeInTheDocument();
});

it('filtra notificaciones y avisa a la aplicación al marcar una como leída desde el enlace', async () => {
  respond({
    '/notifications': [
      { id: 'n1', type: 'REEMPLAZO', message: 'Reemplazo pendiente', is_read: false, link: '/justifications' },
      { id: 'n2', type: 'CUENTA', message: 'Perfil actualizado', is_read: true },
    ],
    '/auth/csrf': { token: 'test', headerName: 'X-CSRF' },
    '/notifications/n1/read': {},
  });
  render(<MemoryRouter><NotificationsPage user={volunteer}/></MemoryRouter>);
  expect(await screen.findByText('Perfil actualizado')).toBeVisible();
  fireEvent.click(screen.getByRole('button', { name: 'No leídas' }));
  expect(screen.queryByText('Perfil actualizado')).not.toBeInTheDocument();
  const notice = screen.getByText('Reemplazo pendiente').closest('article')!;
  fireEvent.click(within(notice).getByRole('link', { name: /ver detalle/i }));
  await waitFor(() => expect(fetch).toHaveBeenCalledWith('/api/v1/notifications/n1/read', expect.objectContaining({ method: 'POST' })));
  await waitFor(() => expect(vi.mocked(fetch).mock.calls.filter(([url]) => url === '/api/v1/notifications')).toHaveLength(2));
});

it('muestra el cierre mensual pendiente y permite consultar el reporte anual', async () => {
  const year = Number(monthNow().slice(0, 4));
  respond({
    '/reports?month=2025-01': [{ id: 'v1', name: 'Ana', hours: 12 }],
    '/reports/status?month=2025-01': { status: 'PENDIENTE', overdue: true },
    [`/reports/annual?year=${year}`]: [{ id: 'v1', name: 'Ana', hours: 120, months: [] }],
  });
  render(<MemoryRouter initialEntries={['/reports?month=2025-01']}><ReportsPage/></MemoryRouter>);
  expect(await screen.findByText(/Publicación pendiente fuera del plazo/)).toBeVisible();
  expect(screen.queryByRole('button', { name: 'Aprobar y publicar mes' })).not.toBeInTheDocument();
  fireEvent.click(screen.getByRole('checkbox', { name: /revisé los resultados/i }));
  expect(screen.getByRole('button', { name: 'Aprobar y publicar mes' })).toBeEnabled();
  fireEvent.click(screen.getByRole('button', { name: 'Reporte anual' }));
  expect(await screen.findByText(/Ana · Saldo anual: 120 h/)).toBeVisible();
  fireEvent.change(screen.getByRole('spinbutton', { name: 'Año del reporte' }), { target: { value: '11' } });
  expect(screen.getByText('Introduce un año entre 1900 y 9999.')).toBeVisible();
  expect(screen.queryByText(/Ana · Saldo anual/)).not.toBeInTheDocument();
});
